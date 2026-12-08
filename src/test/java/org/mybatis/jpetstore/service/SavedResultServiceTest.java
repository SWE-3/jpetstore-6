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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.mybatis.jpetstore.domain.SavedResult;
import org.mybatis.jpetstore.mapper.ItemMapper;
import org.mybatis.jpetstore.mapper.SavedResultMapper;
import org.springframework.mock.web.MockHttpSession;

class SavedResultServiceTest {
  private final ItemMapper items = mock(ItemMapper.class);
  private final SavedResultMapper mapper = mock(SavedResultMapper.class);
  private final SavedResultService history = new SavedResultService(mapper, mock(CarePlanService.class),
      mock(SupplyEstimateService.class), items, mock(ItemSalePolicy.class));

  @Test
  void missingProductKeepsSavedPlanAndSupplyName() {
    SavedResult row = new SavedResult();
    row.snapshot = "{\"version\":1,\"plan\":{\"preparation\":[\"saved\"]},\"supplies\":[{\"itemId\":\"missing\",\"name\":\"fixture\"}]}";
    Map<String, Object> result = history.content(row);
    assertThat(result.get("plan")).isEqualTo(Map.of("preparation", List.of("saved")));
    assertThat(result.get("supplies")).isEqualTo(List.of(Map.of("itemId", "missing", "name", "fixture")));
    verify(items).getSupplyCatalogItem("missing");
  }

  @Test
  void expiredSessionCannotReadOrWrite() {
    MockHttpSession expired = new MockHttpSession();
    expired.invalidate();
    assertThatThrownBy(() -> history.list(expired, 1)).isInstanceOf(SavedResultService.SignInRequired.class);
    assertThatThrownBy(() -> history.save(expired, "", "", null, false))
        .isInstanceOf(SavedResultService.SignInRequired.class);
    assertThatThrownBy(() -> history.image(null, 1)).isInstanceOf(SavedResultService.SignInRequired.class);
    assertThatThrownBy(() -> history.delete(null, 1)).isInstanceOf(SavedResultService.SignInRequired.class);
    verifyNoInteractions(mapper);
  }

  @Test
  void unknownSnapshotVersionIsRejectedBeforeProductLookup() {
    SavedResult row = new SavedResult();
    row.snapshot = "{\"version\":2}";
    assertThatThrownBy(() -> history.content(row)).isInstanceOf(SavedResultService.InvalidResult.class);
    verifyNoInteractions(items);
  }
}
