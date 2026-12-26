(ns drift-lens.server
  (:require [clojure.edn :as edn]
            [clojure.java.io :as io]
            [org.httpkit.server :as http]
            [drift-lens.core :as core]))

(def db-file (io/file (or (System/getenv "DATA_FILE") "/data/drift-lens.edn")))

(defn load-state []
  (if (.exists db-file)
    (edn/read-string (slurp db-file))
    (into {} (map (juxt :card/id identity) core/initial-cards))))

(defonce cards-atom (atom (load-state)))

(defn persist! [m]
  (io/make-parents db-file)
  (spit db-file (pr-str m))
  m)

(defn all-cards []
  (vec (vals @cards-atom)))

(def index-html
  "<!DOCTYPE html>
<html lang=\"ru\">
<head>
  <meta charset=\"UTF-8\">
  <meta name=\"viewport\" content=\"width=device-width, initial-scale=1.0\">
  <title>Drift Lens — Strategic Radar</title>
  <link rel=\"stylesheet\" href=\"/vendor/tailwind.min.css\">
  <script src=\"/vendor/scittle.js\"></script>
  <script src=\"/vendor/scittle.replicant.js\"></script>
  <script type=\"application/x-scittle\" src=\"/app.cljs\"></script>
</head>
<body class=\"bg-slate-950 text-slate-100 min-h-screen antialiased selection:bg-emerald-500/30\">
  <div id=\"app\"></div>
</body>
</html>")

(defn serve-file [path content-type]
  (let [f (io/file path)]
    (if (.exists f)
      {:status 200 :headers {"Content-Type" content-type} :body (slurp f)}
      {:status 404 :body (str "Missing file: " path)})))

(defn route [{:keys [request-method uri body query-string]}]
  (case [request-method uri]
    [:get "/"]
    {:status 200 :headers {"Content-Type" "text/html; charset=utf-8"} :body index-html}

    [:get "/app.cljs"]
    (serve-file "public/app.cljs" "application/x-scittle; charset=utf-8")

    [:get "/vendor/tailwind.min.css"]
    (serve-file "public/vendor/tailwind.min.css" "text/css; charset=utf-8")

    [:get "/vendor/scittle.js"]
    (serve-file "public/vendor/scittle.js" "application/javascript; charset=utf-8")

    [:get "/vendor/scittle.replicant.js"]
    (serve-file "public/vendor/scittle.replicant.js" "application/javascript; charset=utf-8")

    [:get "/api/cards"]
    {:status 200 :headers {"Content-Type" "application/edn; charset=utf-8"} :body (pr-str (all-cards))}

    [:post "/api/cards"]
    (let [card (core/parse-card-payload (slurp body))]
      (persist! (swap! cards-atom assoc (:card/id card) card))
      {:status 200 :headers {"Content-Type" "application/edn; charset=utf-8"} :body (pr-str card)})

    [:delete "/api/cards"]
    (let [id (second (re-find #"id=([^&]+)" (or query-string "")))]
      (when id (persist! (swap! cards-atom dissoc id)))
      {:status 200 :headers {"Content-Type" "application/edn; charset=utf-8"} :body (pr-str {:deleted id})})

    [:get "/api/export"]
    (let [fmt (or (second (re-find #"fmt=([^&]+)" (or query-string ""))) "edn")
          ct  (if (= fmt "json") "application/json" "application/edn")]
      {:status 200 :headers {"Content-Type" (str ct "; charset=utf-8")} :body (core/format-export (all-cards) fmt)})

    {:status 404 :body "Not Found"}))

(defn handler [req]
  (let [res (route req)]
    (println (str "[REQ] " (.toUpperCase (name (:request-method req))) " " (:uri req) " -> " (:status res)))
    res))

(defn -main [& _]
  (persist! @cards-atom)
  (http/run-server handler {:ip "0.0.0.0" :port 3000})
  (try (http/run-server handler {:ip "0.0.0.0" :port 80})
       (catch Exception e (println "[WARN] Port 80 skipped:" (.getMessage e))))
  (println "[READY] Drift Lens listening on 0.0.0.0:3000 and 80")
  @(promise))
