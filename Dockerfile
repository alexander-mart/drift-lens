FROM debian:bookworm-slim

RUN apt-get update && apt-get install -y --no-install-recommends curl ca-certificates unzip     && curl -sLO https://raw.githubusercontent.com/babashka/babashka/master/install     && chmod +x install && ./install && rm install     && apt-get purge -y curl unzip && apt-get autoremove -y && rm -rf /var/lib/apt/lists/*

WORKDIR /app

RUN bb -e "(require '[babashka.pods :as pods]) (pods/load-pod 'huahaiy/datalevin \"0.9.18\")"

COPY bb.edn .
COPY src ./src
COPY public ./public

RUN mkdir -p /data

ENV PORT=3000
ENV DATA_DIR=/data/drift-lens

EXPOSE 3000

CMD ["bb", "-m", "drift-lens.server"]
