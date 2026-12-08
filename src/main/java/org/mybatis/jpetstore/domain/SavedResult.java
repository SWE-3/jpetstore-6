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
package org.mybatis.jpetstore.domain;

import java.sql.Timestamp;

/** MyBatis projections. List and detail queries exclude the private binary column. */
public class SavedResult {
  public long id;
  public String owner;
  public String saveKey;
  public String animalName;
  public String animalId;
  public Timestamp savedAt;
  public String snapshot;
  public String imageType;
  public byte[] imageData;

  public long getId() {
    return id;
  }

  public String getAnimalName() {
    return animalName;
  }

  public Timestamp getSavedAt() {
    return savedAt;
  }

  public String getImageType() {
    return imageType;
  }

  public String getAnimalId() {
    return animalId;
  }
}
