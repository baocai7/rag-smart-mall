# syntax=docker/dockerfile:1
FROM docker.elastic.co/elasticsearch/elasticsearch:8.15.3

# Pin the official plugin bytes as well as the ES/plugin version.
ADD --chown=elasticsearch:root --chmod=0644 \
    --checksum=sha256:93d5fe19901e6002ba112f4eaf223b608f07550d7e084f3cd8274f43baa5e466 \
    https://get.infini.cloud/elasticsearch/analysis-ik/8.15.3 /tmp/analysis-ik-8.15.3.zip
RUN bin/elasticsearch-plugin install --batch file:///tmp/analysis-ik-8.15.3.zip \
    && rm /tmp/analysis-ik-8.15.3.zip
