MyBatis JPetStore
=================

[![Java CI](https://github.com/mybatis/jpetstore-6/actions/workflows/ci.yaml/badge.svg)](https://github.com/mybatis/jpetstore-6/actions/workflows/ci.yaml)
[![Container Support](https://github.com/mybatis/jpetstore-6/actions/workflows/support.yaml/badge.svg)](https://github.com/mybatis/jpetstore-6/actions/workflows/support.yaml)
[![Coverage Status](https://coveralls.io/repos/github/mybatis/jpetstore-6/badge.svg?branch=master)](https://coveralls.io/github/mybatis/jpetstore-6?branch=master)
[![Docs](https://img.shields.io/badge/docs-mybatis.org-blue?logo=github)](https://mybatis.org/jpetstore-6/)
[![License](https://img.shields.io/:license-apache-brightgreen.svg)](https://www.apache.org/licenses/LICENSE-2.0.html)

![mybatis-jpetstore](https://mybatis.org/images/mybatis-logo.png)

JPetStore 6 is a full web application built on top of MyBatis 3 and Spring 5.

## Other versions that you may want to know about

- JPetstore on top of Spring, Spring MVC, MyBatis 3, and Spring Security https://github.com/making/spring-jpetstore
- JPetstore with Vaadin and Spring Boot with Java Config https://github.com/igor-baiborodine/jpetstore-6-vaadin-spring-boot
- JPetstore on MyBatis Spring Boot Starter https://github.com/kazuki43zoo/mybatis-spring-boot-jpetstore

## Windows PowerShell 로컬 실행

[PostgreSQL 설정 가이드](docs/POSTGRESQL_SETUP.md)에 따라 전용 개발 DB를 생성하고, 새 빈 DB에 스키마와 시드를 적용합니다. 프로젝트 루트에 `.env`가 없으면 `.env.example`을 복사하여 세 DB 환경변수를 입력합니다.

```powershell
.\run-local.ps1
```

스크립트가 DB 연결과 8080 포트를 확인하고 Maven Wrapper로 빌드한 후 Tomcat을 실행합니다. Tomcat 시작 로그를 확인한 뒤 `http://localhost:8080/jpetstore/`에 접속합니다. 종료는 실행한 창에서 Ctrl+C를 누릅니다.

- 8080이 사용 중이면 표시된 PID와 프로세스를 확인하고 해당 앱을 정상 종료한 뒤 다시 실행합니다.
- 환경변수 오류가 나면 루트의 `.env` 위치와 누락된 변수 이름을 확인합니다. 값과 비밀번호는 공유하지 않습니다.
- 실행 정책으로 제한되면 정책이 허용하는 환경에서 `powershell.exe -NoProfile -ExecutionPolicy Bypass -File ".\run-local.ps1"`을 사용합니다. 이 옵션은 해당 PowerShell 프로세스에 적용됩니다.

## Run on Application Server
Running JPetStore sample under Tomcat (using the [cargo-maven2-plugin](https://codehaus-cargo.github.io/cargo/Maven2+plugin.html)).

- Clone this repository

  ```
  $ git clone https://github.com/SWE-3/jpetstore-6.git
  ```

- Build war file

  ```
  $ cd jpetstore-6
  $ ./mvnw clean package
  ```

- Startup the Tomcat server and deploy web application

  Initialize PostgreSQL, copy `.env.example` to `.env`, and fill in your local connection settings. Load the file into the shell or configure IntelliJ before starting Maven or Tomcat. [PostgreSQL setup](docs/POSTGRESQL_SETUP.md)

  ```
  $ ./mvnw cargo:run -P tomcat9
  ```

  > Note:
  >
  > We provide maven profiles per application server as follow:
  >
  > | Profile             | Description                         |
  > | ------------------- | ----------------------------------- |
  > | tomcat9 (preferred) | Running under the Tomcat 9.0        |
  > | glassfish5          | Running under the GlassFish 5       |
  > | jetty12-ee8         | Running under the Jetty 12          |
  > | liberty26-ee8       | Running under the WebSphere Liberty |
  > | payara5             | Running under the Payara 5          |
  > | resin4              | Running under the Resin 4           |
  > | tomee8              | Running under the TomEE 8.0         |
  > | wildfly26           | Running under the WildFly 26        |

- Run application in browser http://localhost:8080/jpetstore/
- Select **JPetAIdopt** in the store menu to enter living conditions.
- Press Ctrl-C to stop the server.

- When using 'glassfish5', it must run under java 8 as it does not work with newer versions.  The code is set to 'D:/jdk/jdk-1.8.0.501'.  Your usage likely differs, so simply call with '-Dcargo.java.home=PATH-TO-JDK8'.
- When using 'payara', the full maven build must run under java 17, this is unlike glassfish5 due to how it connects with cargo.  In that case, use '-Denforcer.skip=true' to accomplish.

## Run on Docker

Fill in `.env` first. Use a JDBC hostname reachable from the container.

```
docker build . -t jpetstore
docker run -p 8080:8080 -e JPETSTORE_DB_URL -e JPETSTORE_DB_USER -e JPETSTORE_DB_PASSWORD jpetstore
```
Load the shell environment before using `docker run`. Docker Compose reads the file directly:
```
docker compose --env-file .env up --build -d
```

## Try integration tests

Perform integration tests for screen transition with an initialized, isolated PostgreSQL database. See [PostgreSQL setup](docs/POSTGRESQL_SETUP.md).

```
$ ./mvnw clean verify -P tomcat9
```
