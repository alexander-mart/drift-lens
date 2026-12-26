FROM debian:bookworm-slim

RUN apt-get update && apt-get install -y --no-install-recommends curl ca-certificates unzip     && curl -fsSL -O https://raw.githubusercontent.com/babashka/babashka/master/install     && chmod +x install && ./install && rm install     && mkdir -p /app/public/vendor     && curl -fsSL https://cdn.jsdelivr.net/npm/scittle@0.8.34/dist/scittle.js -o /app/public/vendor/scittle.js     && curl -fsSL https://cdn.jsdelivr.net/npm/scittle@0.8.34/dist/scittle.replicant.js -o /app/public/vendor/scittle.replicant.js     && curl -fsSL https://cdn.jsdelivr.net/npm/tailwindcss@2.2.19/dist/tailwind.min.css -o /app/public/vendor/tailwind.min.css     && apt-get purge -y curl unzip && apt-get autoremove -y && rm -rf /var/lib/apt/lists/*

WORKDIR /app

RUN bb -e "(require '[babashka.pods :as pods]) (pods/load-pod 'huahaiy/datalevin \"0.9.18\")"

COPY bb.edn .
COPY src ./src
COPY public/app.cljs ./public/app.cljs

RUN mkdir -p /data

ENV PORT=3000
ENV DATA_DIR=/data/drift-lens

EXPOSE 80 3000

CMD ["bb", "-m", "drift-lens.server"]
