# The payment API and the fake bank, from one build. Two targets: payment-api and fake-bank.
# The JDK and Maven stay in the build stage. The final images have a JRE, one jar and a user without rights.

FROM maven:3.9.16-eclipse-temurin-25 AS build
WORKDIR /src
# Libraries first: this slow step is only repeated when a pom.xml changes.
COPY pom.xml ./
COPY fake-bank/pom.xml fake-bank/
COPY payment-api/pom.xml payment-api/
RUN mvn -q -B dependency:go-offline
COPY fake-bank/src/main fake-bank/src/main
COPY payment-api/src/main payment-api/src/main
# The tests need Docker, which an image build does not have. CI runs them on every pull request.
RUN mvn -q -B package -Dmaven.test.skip=true \
    && cp fake-bank/target/fake-bank-*.jar /src/fake-bank.jar \
    && cp payment-api/target/payment-api-*.jar /src/payment-api.jar

FROM eclipse-temurin:25-jre AS runtime
RUN useradd --system --no-create-home --shell /usr/sbin/nologin app
WORKDIR /app
USER app
ENV TZ=UTC
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-Duser.timezone=UTC", "-jar", "/app/app.jar"]

FROM runtime AS fake-bank
COPY --from=build /src/fake-bank.jar app.jar
EXPOSE 8091

FROM runtime AS payment-api
COPY --from=build /src/payment-api.jar app.jar
EXPOSE 8090
