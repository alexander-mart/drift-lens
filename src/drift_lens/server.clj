(ns drift-lens.server
  (:require [babashka.pods :as pods]
            [clojure.java.io :as io]
            [clojure.string :as str]
            [org.httpkit.server :as http]
            [drift-lens.core :as core]))

(pods/load-pod 'huahaiy/datalevin "0.9.18")
(require '[pod.huahaiy.datalevin :as d])

(def db-path (or (System/getenv "DATA_DIR") "data/drift-lens"))

(defn init-db! []
  (let [conn (d/get-conn db-path core/schema)]
    (when (empty? (d/q '[:find ?e :where [?e :card/id]] (d/db conn)))
      (d/transact! conn core/initial-cards))
    conn))

(defn all-cards [conn]
  (mapv first
        (d/q '[:find (pull ?e [:card/id :card/title :card/x :card/y :card/note])
               :where [?e :card/id]]
             (d/db conn))))

(def cdn-tailwind  (str "https://" "https://tailwindcss.com"))
(def cdn-scittle   (str "https://" "cdn.jsdelivr.net/npm/" "scittle@0.6.17/dist/scittle.js"))
(def cdn-replicant (str "https://" "cdn.jsdelivr.net/npm/" "scittle@0.6.17/dist/scittle.replicant.js"))

(def index-html
  (str "<!DOCTYPE html>
<html lang=\"ru\">
<head>
  <meta charset=\"UTF-8\">
  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">
  <title>Drift Lens — Strategic Radar</title>
  <script src=\"" cdn-tailwind "\"></script>
  <script src=\"" cdn-scittle "\"></script>
  <script src=\"" cdn-replicant "\"></script>
  <script type=\"application/x-scittle\" src=\"/app.cljs\"></script>
</head>
<body class=\"bg-slate-950 text-slate-100 min-h-screen antialiased selection:bg-emerald-500/30\">
  <div id=\"app\"></div>
</body>
</html>"))

(defn handler [conn {:keys [request-method uri body query-string]}]
  (case [request-method uri]
    [:get "/"]
    {:status 200 :headers {"Content-Type" "text/html; charset=utf-8"} :body index-html}

    [:get "/app.cljs"]
    {:status 200 :headers {"Content-Type" "application/x-scittle; charset=utf-8"} :body (slurp (io/file "public/app.cljs"))}

    [:get "/api/cards"]
    {:status 200 :headers {"Content-Type" "application/edn; charset=utf-8"} :body (pr-str (all-cards conn))}

    [:post "/api/cards"]
    (let [card (core/parse-card-payload (slurp body))]
      (d/transact! conn [card])
      {:status 200 :headers {"Content-Type" "application/edn; charset=utf-8"} :body (pr-str card)})

    [:delete "/api/cards"]
    (let [id (second (re-find #"id=([^&]+)" (or query-string "")))]
      (when id (d/transact! conn [[:db/retractEntity [:card/id id]]]))
      {:status 200 :headers {"Content-Type" "application/edn; charset=utf-8"} :body (pr-str {:deleted id})})

    [:get "/api/export"]
    (let [fmt (or (second (re-find #"fmt=([^&]+)" (or query-string ""))) "edn")
          ct  (if (= fmt "json") "application/json" "application/edn")]
      {:status 200 :headers {"Content-Type" (str ct "; charset=utf-8")} :body (core/format-export (all-cards conn) fmt)})

    {:status 404 :body "Not Found"}))

(defn -main [& _]
  (let [port (Integer/parseInt (or (System/getenv "PORT") "3000"))
        conn (init-db!)]
    (println (str "Drift Lens listening on 0.0.0.0:" port " | DB: " db-path))
    (http/run-server #(handler conn %) {:ip "0.0.0.0" :port port})
    @(promise)))
