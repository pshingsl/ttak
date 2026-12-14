# =====================================================================
# 정산 서버 이미지 (docker-compose.yml, NFR-MNT-04)
#   1단계(build): JDK로 실행 가능한 jar를 만든다. 테스트는 CI가 돌리므로 여기서는 건너뛴다
#   2단계(실행) : JRE만 있는 작은 이미지에 jar 하나만 옮긴다 (소스·Gradle·.env는 들어가지 않음)
# 태그: 21 계열 (latest 금지, tech-stack.md 4장). 정확한 버전 고정은 첫 배포 때 (#13). 둘 다 ARM 지원
# =====================================================================

FROM eclipse-temurin:21-jdk AS build
WORKDIR /workspace

# 의존성 내려받기를 먼저 해 둔다: build.gradle이 그대로면 다음 빌드는 이 층을 다시 쓴다 (소스만 바뀌면 빠름)
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
# 윈도우에서 받은 gradlew는 줄 끝이 CRLF이거나 실행 권한이 없을 수 있다 → LF로 바꾸고 실행 권한
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew && ./gradlew dependencies --no-daemon -q > /dev/null

COPY src src
RUN ./gradlew bootJar --no-daemon -x test \
    && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} app.jar \;


FROM eclipse-temurin:21-jre
WORKDIR /app

# root가 아닌 계정으로 실행한다 (컨테이너가 뚫려도 권한을 좁힘)
RUN groupadd --system app && useradd --system --gid app --no-create-home app
# 상품 이미지 폴더 (8-2). docker-compose.yml이 images 볼륨을 여기에 붙인다
RUN mkdir -p /app/data/images && chown -R app:app /app/data

COPY --from=build /workspace/app.jar app.jar
USER app

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]