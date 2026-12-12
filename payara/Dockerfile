FROM maven:3.9-eclipse-temurin-17 AS driver
RUN mvn -B -ntp org.apache.maven.plugins:maven-dependency-plugin:3.7.1:copy \
    -Dartifact=com.mysql:mysql-connector-j:8.4.0 -DoutputDirectory=/jdbc

FROM payara/server-full:7.2026.8
COPY --from=driver /jdbc/mysql-connector-j-8.4.0.jar /opt/payara/appserver/glassfish/domains/domain1/lib/
