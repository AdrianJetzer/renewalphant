# Image des Backends. Gebaut mit dem Repo als Kontext: docker build -f backend/Dockerfile .
# Die Tests laufen vorher in der CI; hier wird nur noch gebaut.
FROM eclipse-temurin:21.0.13_9-jdk-noble AS bau
WORKDIR /quelle/backend
COPY backend/ ./
RUN --mount=type=cache,target=/root/.gradle ./gradlew --no-daemon -q :http:installDist

FROM eclipse-temurin:21.0.13_9-jre-noble
COPY --from=bau /quelle/backend/http/build/install/waechter /app
ENV PATH=/app/bin:$PATH \
    PORT=8080 \
    DATENBANK_PFAD=/daten/waechter.db
# Derselbe Nutzer wie auf dem Server, damit dort auch der Backup-Cronjob die Datenbank lesen darf.
USER 1000:1000
WORKDIR /daten
EXPOSE 8080
# Das JRE-Image hat kein curl: Bash fragt selbst nach. Ohne Session ist 401 die erwartete Antwort.
HEALTHCHECK --interval=10s --timeout=3s --start-period=30s --retries=3 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/$PORT && printf "GET /api/uebersicht HTTP/1.0\r\n\r\n" >&3 && head -n 1 <&3 | grep -q "^HTTP/1.[01] 401"'
ENTRYPOINT ["waechter"]
