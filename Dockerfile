FROM babashka/babashka:latest

WORKDIR /app

# Предзагрузка pod huahaiy/datalevin при сборке образа (для мгновенного старта)
RUN bb -e "(require '[babashka.pods :as pods]) (pods/load-pod 'huahaiy/datalevin \"0.9.18\")"

COPY bb.edn .
COPY src ./src
COPY public ./public

RUN mkdir -p /data

ENV PORT=3000
ENV DATA_DIR=/data/drift-lens

EXPOSE 3000

CMD ["bb", "-m", "drift-lens.server"]
