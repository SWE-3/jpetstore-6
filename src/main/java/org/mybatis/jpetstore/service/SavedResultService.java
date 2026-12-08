/*
 *    Copyright 2010-2026 the original author or authors.
 *
 *    Licensed under the Apache License, Version 2.0 (the "License");
 *    you may not use this file except in compliance with the License.
 *    You may obtain a copy of the License at
 *
 *       https://www.apache.org/licenses/LICENSE-2.0
 *
 *    Unless required by applicable law or agreed to in writing, software
 *    distributed under the License is distributed on an "AS IS" BASIS,
 *    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *    See the License for the specific language governing permissions and
 *    limitations under the License.
 */
package org.mybatis.jpetstore.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import javax.servlet.http.HttpSession;

import org.mybatis.jpetstore.domain.AdoptionFlow;
import org.mybatis.jpetstore.domain.AdoptionPhoto;
import org.mybatis.jpetstore.domain.PhotoCompositeJob;
import org.mybatis.jpetstore.domain.SavedResult;
import org.mybatis.jpetstore.domain.SupplyCatalogItem;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.mapper.SavedResultMapper;
import org.mybatis.jpetstore.web.controllers.AccountController.AccountSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.WebUtils;

@Service
public class SavedResultService {
  private static final ObjectMapper JSON = new ObjectMapper();
  private final SavedResultMapper results;
  private final CarePlanService plans;
  private final SupplyEstimateService supplies;
  private final ItemMapper items;
  private final ItemSalePolicy sales;

  public SavedResultService(SavedResultMapper results, CarePlanService plans, SupplyEstimateService supplies,
      ItemMapper items, ItemSalePolicy sales) {
    this.results = results;
    this.plans = plans;
    this.supplies = supplies;
    this.items = items;
    this.sales = sales;
  }

  public static class SignInRequired extends RuntimeException {
    private static final long serialVersionUID = 1L;
  }

  public static class InvalidResult extends RuntimeException {
    private static final long serialVersionUID = 1L;
  }

  public static class NotFound extends RuntimeException {
    private static final long serialVersionUID = 1L;
  }

  private static String owner(HttpSession session) {
    Object principal;
    try {
      principal = session == null ? null : session.getAttribute("accountBean");
    } catch (IllegalStateException expired) {
      throw new SignInRequired();
    }
    if (!(principal instanceof AccountSession) || !((AccountSession) principal).isAuthenticated()) {
      throw new SignInRequired();
    }
    return ((AccountSession) principal).getAccount().getUsername();
  }

  @Transactional
  public long save(HttpSession session, String revision, String planId, String imageId, boolean consent) {
    String user = owner(session);
    synchronized (WebUtils.getSessionMutex(session)) {
      AdoptionFlow flow = (AdoptionFlow) session.getAttribute(AdoptionFlow.SESSION_ATTRIBUTE);
      if (flow == null || !flow.getRevision().toString().equals(revision)
          || !plans.canEnter(session, flow.getRevision(), flow.getSelectedAnimalId())) {
        throw new InvalidResult();
      }
      CarePlanService.Status status = plans.find(session, flow.getRevision(), flow.getSelectedAnimalId())
          .orElseThrow(InvalidResult::new);
      ResultSnapshot.Selection selection = (ResultSnapshot.Selection) session
          .getAttribute(ResultSnapshot.Selection.class.getName());
      if (status.state != CarePlanService.State.SUCCEEDED || !status.requestId.toString().equals(planId)
          || selection == null || !selection.revision.equals(flow.getRevision())) {
        throw new InvalidResult();
      }
      ResultSnapshot.Animal selected = selection.animals.stream().filter(a -> a.id.equals(flow.getSelectedAnimalId()))
          .findFirst().orElseThrow(InvalidResult::new);
      ResultSnapshot snapshot = new ResultSnapshot();
      snapshot.conditions = flow.getConditions();
      snapshot.selectedAnimalId = selected.id;
      snapshot.recommendations = selection.animals;
      snapshot.plan = status.plan;
      snapshot.generatedAt = status.generatedAt.toString();
      supplies.estimate(session, flow.getRevision(), selected.id, Collections.emptySet())
          .ifPresent(e -> e.lines.forEach(line -> snapshot.supplies.add(new ResultSnapshot.SupplyRef(line.supply))));
      SavedResult row = new SavedResult();
      row.owner = user;
      row.animalName = selected.name;
      row.saveKey = planId;
      PhotoCompositeJob job = flow.getCompositeJob();
      if (consent) {
        if (job == null || job.getState() != PhotoCompositeJob.State.SUCCEEDED
            || !job.getTicket().jobId.toString().equals(imageId) || flow.getPhoto() == null
            || !flow.matchesSelection(job.getTicket().revision, job.getTicket().productId)
            || !flow.getPhoto().getId().equals(job.getTicket().photoId)) {
          throw new InvalidResult();
        }
        AdoptionPhoto image = job.getResult();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(image.getSize());
        try {
          image.writeTo(bytes);
        } catch (IOException ex) {
          throw new IllegalStateException(ex);
        }
        row.imageType = image.getContentType();
        row.imageData = bytes.toByteArray();
        row.saveKey += "/" + job.getTicket().jobId;
      }
      try {
        row.snapshot = JSON.writeValueAsString(snapshot);
      } catch (IOException ex) {
        throw new IllegalStateException(ex);
      }
      results.insert(row);
      Long id = results.savedId(user, row.saveKey);
      if (id == null) {
        // A simultaneous owner deletion can win after a duplicate insert.
        throw new NotFound();
      }
      return id;
    }
  }

  public List<SavedResult> list(HttpSession session, int page) {
    return results.list(owner(session), ((long) page - 1) * 20);
  }

  public SavedResult detail(HttpSession session, long id) {
    SavedResult row = results.detail(owner(session), id);
    if (row == null) {
      throw new NotFound();
    }
    return row;
  }

  public Map<String, Object> content(SavedResult row) {
    try {
      Map<String, Object> content = JSON.readValue(row.snapshot, new TypeReference<Map<String, Object>>() {
      });
      if (!Integer.valueOf(1).equals(content.get("version"))) {
        throw new InvalidResult();
      }
      @SuppressWarnings("unchecked")
      List<Map<String, Object>> refs = (List<Map<String, Object>>) content.get("supplies");
      for (Map<String, Object> ref : refs) {
        String itemId = (String) ref.get("itemId");
        SupplyCatalogItem item = itemId == null ? null : items.getSupplyCatalogItem(itemId);
        if (item != null && item.productId.equals(ref.get("productId"))) {
          ref.put("price", item.listPrice);
          ref.put("stock", item.inventoryQuantity);
          ref.put("status", sales.statusOf(item.saleStatusCode).name());
        }
      }
      return content;
    } catch (IOException ex) {
      throw new IllegalStateException(ex);
    }
  }

  public SavedResult image(HttpSession session, long id) {
    SavedResult image = results.image(owner(session), id);
    if (image == null) {
      throw new NotFound();
    }
    return image;
  }

  @Transactional
  public void delete(HttpSession session, long id) {
    if (results.delete(owner(session), id) == 0) {
      throw new NotFound();
    }
  }
}
