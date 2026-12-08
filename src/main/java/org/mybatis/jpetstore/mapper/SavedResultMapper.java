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
package org.mybatis.jpetstore.mapper;

import java.util.List;

import org.apache.ibatis.annotations.Param;
import org.mybatis.jpetstore.domain.SavedResult;

public interface SavedResultMapper {
  int insert(SavedResult result);

  Long savedId(@Param("owner") String owner, @Param("key") String key);

  List<SavedResult> list(@Param("owner") String owner, @Param("offset") long offset);

  SavedResult detail(@Param("owner") String owner, @Param("id") long id);

  SavedResult image(@Param("owner") String owner, @Param("id") long id);

  int delete(@Param("owner") String owner, @Param("id") long id);
}
