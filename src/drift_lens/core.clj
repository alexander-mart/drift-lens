(ns drift-lens.core
  (:require [clojure.edn :as edn]
            [cheshire.core :as json]))

(def schema
  {:card/id    {:db/valueType :db.type/string :db/unique :db.unique/identity}
   :card/title {:db/valueType :db.type/string}
   :card/x     {:db/valueType :db.type/double}
   :card/y     {:db/valueType :db.type/double}
   :card/note  {:db/valueType :db.type/string}})

(def initial-cards
  [{:card/id "c1" :card/title "Ядро Digital Twin" :card/x 88.0 :card/y 88.0 :card/note "Фундаментальная архитектура"}
   {:card/id "c2" :card/title "Единая база контекста" :card/x 82.0 :card/y 76.0 :card/note "Master EDN/Datalog хранилище"}
   {:card/id "c3" :card/title "Агрегатор новостей (топы)" :card/x 85.0 :card/y 22.0 :card/note "Отдать ИИ-агентам / RSS"}
   {:card/id "c4" :card/title "Логирование тулзов" :card/x 72.0 :card/y 32.0 :card/note "Собрать из готовых кубиков"}
   {:card/id "c5" :card/title "Сложный модуль под гипотезу" :card/x 25.0 :card/y 82.0 :card/note "СТОП: не кодить без проверки"}
   {:card/id "c6" :card/title "Разовый парсер на завтра" :card/x 20.0 :card/y 18.0 :card/note "Скрипт от агента за 5 минут"}])

(defn classify-zone [x y]
  (cond
    (and (>= x 50.0) (>= y 50.0)) {:zone :core      :label "Главный фокус / Ядро"  :action "Инвестировать личное время и R&D"}
    (and (>= x 50.0) (< y 50.0))  {:zone :autopilot :label "Автопилот / Агенты"    :action "Закрыть готовым тулом или агентом"}
    (and (< x 50.0)  (>= y 50.0)) {:zone :trap      :label "Красный флаг / Ловушка" :action "СТОП: не писать код для гипотезы"}
    :else                         {:zone :sandbox   :label "Песочница / Отложить"  :action "Разовый скрипт или само отвалится"}))

(defn enrich-card [card]
  (merge card (classify-zone (:card/x card) (:card/y card))))

(defn format-export [cards fmt]
  (let [enriched (mapv enrich-card (sort-by :card/id cards))]
    (if (= fmt "json")
      (json/generate-string enriched {:pretty true})
      (pr-str enriched))))

(defn parse-card-payload [body-str]
  (let [data (edn/read-string body-str)]
    {:card/id    (str (:card/id data))
     :card/title (str (:card/title data))
     :card/x     (double (or (:card/x data) 50.0))
     :card/y     (double (or (:card/y data) 50.0))
     :card/note  (str (or (:card/note data) ""))}))
