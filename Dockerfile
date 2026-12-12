ARG JAVA_VERSION=21
FROM eclipse-temurin:${JAVA_VERSION}-jdk-jammy
RUN apt-get update && apt-get install -y --no-install-recommends \
    bash curl netcat-openbsd python3 procps time git ca-certificates \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /workspace
COPY . .
ARG SOURCE_REVISION=unknown
LABEL org.opencontainers.image.revision=$SOURCE_REVISION
ENV LOOMLAB_REVISION=$SOURCE_REVISION
ENTRYPOINT ["python3", "lab/run.py"]
CMD ["--help"]
