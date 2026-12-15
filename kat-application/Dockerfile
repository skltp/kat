FROM eclipse-temurin:25-jdk-alpine AS jre-build

RUN $JAVA_HOME/bin/jlink \
    --add-modules java.se,jdk.crypto.ec,jdk.crypto.cryptoki,jdk.localedata,jdk.management.agent,jdk.naming.dns,jdk.unsupported,jdk.zipfs \
    --strip-debug \
    --no-man-pages \
    --no-header-files \
    --compress=zip-6 \
    --output /javaruntime

FROM alpine:3

RUN apk add --no-cache ca-certificates fontconfig ttf-dejavu tzdata curl

ENV JAVA_HOME=/opt/java/openjdk \
    PATH="/opt/java/openjdk/bin:${PATH}" \
    BASE_DIR=/opt/kat/ \
    USER=ind-app \
    LOG_DIR=/tmp/log/kat \
    APP_NAME=kat

COPY --from=jre-build /javaruntime $JAVA_HOME

ARG JARFILE=target/kat-application-*.jar
ADD $JARFILE ${BASE_DIR}/${APP_NAME}.jar

RUN adduser -HD -h ${BASE_DIR} -u 1000 ${USER}

WORKDIR ${BASE_DIR}
USER ${USER}
CMD java -XX:MaxRAMPercentage=75 ${JAVA_OPTS} -jar ${APP_NAME}.jar
