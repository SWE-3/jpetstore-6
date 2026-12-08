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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.mybatis.jpetstore.domain.SavedResult;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

@EnabledIfEnvironmentVariable(named = "JPETSTORE_P0_DISPOSABLE_DB", matches = "true")
class SavedResultPostgresqlIT {
  private SqlSessionFactory factory() throws Exception {
    SqlSessionFactoryBean bean = new SqlSessionFactoryBean();
    bean.setDataSource(new DriverManagerDataSource(System.getenv("JPETSTORE_DB_URL"),
        System.getenv("JPETSTORE_DB_USER"), System.getenv("JPETSTORE_DB_PASSWORD")));
    bean.setTransactionFactory(new JdbcTransactionFactory());
    bean.setTypeAliasesPackage("org.mybatis.jpetstore.domain");
    SqlSessionFactory factory = bean.getObject();
    factory.getConfiguration().addMapper(SavedResultMapper.class);
    return factory;
  }

  @Test
  void concurrentSaveSurvivesReopeningSchemaReapplicationAndFailedTransactions() throws Exception {
    SavedResult row = new SavedResult();
    row.owner = "j2ee";
    row.saveKey = UUID.randomUUID().toString();
    row.animalName = "fixture";
    row.snapshot = "{\"version\":1}";
    SqlSessionFactory first = factory();
    ExecutorService workers = Executors.newFixedThreadPool(2);
    CyclicBarrier start = new CyclicBarrier(2);
    Callable<Long> insert = () -> {
      try (SqlSession session = first.openSession(false)) {
        SavedResultMapper mapper = session.getMapper(SavedResultMapper.class);
        start.await(10, TimeUnit.SECONDS);
        mapper.insert(row);
        long id = mapper.savedId(row.owner, row.saveKey);
        session.commit();
        return id;
      }
    };
    try {
      Future<Long> a = workers.submit(insert);
      Future<Long> b = workers.submit(insert);
      long id = a.get(20, TimeUnit.SECONDS);
      assertThat(b.get(20, TimeUnit.SECONDS)).isEqualTo(id);
      try (SqlSession reopened = factory().openSession(true);
          java.sql.Statement schema = reopened.getConnection().createStatement()) {
        schema.execute(
            Files.readString(Paths.get("src/main/resources/database/jpetstore-postgresql-result-history.sql")));
        assertThat(reopened.getMapper(SavedResultMapper.class).detail(row.owner, id).animalName).isEqualTo("fixture");
      }
      try (SqlSession failed = first.openSession(false)) {
        SavedResultMapper mapper = failed.getMapper(SavedResultMapper.class);
        assertThat(mapper.delete(row.owner, id)).isOne();
        row.imageType = "image/png";
        assertThatThrownBy(() -> mapper.insert(row))
            .isInstanceOf(org.apache.ibatis.exceptions.PersistenceException.class);
        failed.rollback();
      }
      try (SqlSession check = first.openSession(true)) {
        assertThat(check.getMapper(SavedResultMapper.class).detail(row.owner, id)).isNotNull();
      }
    } finally {
      workers.shutdownNow();
      try (SqlSession cleanup = first.openSession(true)) {
        SavedResultMapper mapper = cleanup.getMapper(SavedResultMapper.class);
        Long id = mapper.savedId(row.owner, row.saveKey);
        if (id != null) {
          mapper.delete(row.owner, id);
        }
      }
    }
  }
}
