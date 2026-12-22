FROM eclipse-temurin:21-jre-jammy

RUN apt-get update && \
    apt-get install -y --no-install-recommends supervisor && \
    rm -rf /var/lib/apt/lists/*

RUN groupadd --system appuser && useradd --system --gid appuser appuser

WORKDIR /app
COPY target/tempo.jar /app/tempo.jar
COPY cfg/tempo.cfg /app/cfg/tempo.cfg
COPY supervisord.conf /etc/supervisor/conf.d/supervisord.conf

RUN chown -R appuser:appuser /app

CMD ["/usr/bin/supervisord", "-c", "/etc/supervisor/conf.d/supervisord.conf"]
