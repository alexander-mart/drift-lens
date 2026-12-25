(ns drift-lens.app
  (:require [replicant.dom :as r]
            [cljs.reader :as reader]))

(defonce state
  (atom {:cards []
         :selected-id nil
         :draft-title ""
         :draft-note ""
         :export-fmt "edn"
         :toast nil}))

(defn zone-meta [x y]
  (cond
    (and (>= x 50) (>= y 50)) {:key :core      :bg "bg-emerald-500/20 border-emerald-400" :badge "text-emerald-300" :title "Главный фокус / Ядро"  :rule "Инвестировать личное время и глубокий R&D"}
    (and (>= x 50) (< y 50))  {:key :autopilot :bg "bg-sky-500/20 border-sky-400"         :badge "text-sky-300"     :title "Автопилот / Агенты"    :rule "Закрыть готовым тулом или отдать ИИ-агенту"}
    (and (< x 50)  (>= y 50)) {:key :trap      :bg "bg-rose-500/20 border-rose-400"       :badge "text-rose-300"    :title "Красный флаг / Ловушка" :rule "СТОП: запрещено кодить непроверенную гипотезу"}
    :else                     {:key :sandbox   :bg "bg-amber-500/20 border-amber-400"     :badge "text-amber-300"   :title "Песочница / Отложить"  :rule "Разовый скрипт или само отвалится"}))

(defn show-toast! [msg]
  (swap! state assoc :toast msg)
  (js/setTimeout #(swap! state assoc :toast nil) 2500))

(defn fetch-cards! []
  (-> (js/fetch "/api/cards")
      (.then #(.text %))
      (.then #(swap! state assoc :cards (reader/read-string %)))))

(defn save-card! [card]
  (-> (js/fetch "/api/cards" #js {:method "POST" :body (pr-str card)})
      (.then #(.text %))
      (.then (fn [_] (fetch-cards!)))))

(defn delete-card! [id]
  (-> (js/fetch (str "/api/cards?id=" id) #js {:method "DELETE"})
      (.then (fn [_]
               (swap! state assoc :selected-id nil)
               (fetch-cards!)))))

(defn copy-export! [fmt]
  (-> (js/fetch (str "/api/export?fmt=" fmt))
      (.then #(.text %))
      (.then (fn [txt]
               (.writeText js/navigator.clipboard txt)
               (show-toast! (str "Скопировано в " (.toUpperCase fmt) " для ИИ-агентов"))))))

(defn mount-drag [{:replicant/keys [node]}]
  (let [id (.getAttribute node "data-id")
        move (fn [e]
               (when (.-dragging node)
                 (let [rect (.getBoundingClientRect (.-parentElement node))
                       nx (-> (- (.-clientX e) (.-left rect)) (/ (.-width rect)) (* 100) (max 4) (min 96))
                       ny (-> (- (.-bottom rect) (.-clientY e)) (/ (.-height rect)) (* 100) (max 4) (min 96))]
                   (swap! state update :cards (fn [cs] (mapv #(if (= (:card/id %) id) (assoc % :card/x nx :card/y ny) %) cs))))))]
    (.addEventListener node "pointerdown" (fn [e] (set! (.-dragging node) true) (.setPointerCapture node (.-pointerId e)) (swap! state assoc :selected-id id)))
    (.addEventListener node "pointermove" move)
    (.addEventListener node "pointerup" (fn [e] (when (.-dragging node) (set! (.-dragging node) false) (.releasePointerCapture node (.-pointerId e)) (when-let [c (first (filter #(= (:card/id %) id) (:cards @state)))] (save-card! c)))))))

(defn dispatch! [_ [action payload]]
  (case action
    :set-title (swap! state assoc :draft-title payload)
    :set-note  (swap! state assoc :draft-note payload)
    :set-fmt   (swap! state assoc :export-fmt payload)
    :select    (swap! state assoc :selected-id payload)
    :delete    (delete-card! payload)
    :export    (copy-export! (:export-fmt @state))
    :add       (let [{:keys [draft-title draft-note]} @state]
                 (when (seq draft-title)
                   (swap! state assoc :draft-title "" :draft-note "")
                   (save-card! {:card/id (str "c" (.now js/Date)) :card/title draft-title :card/note draft-note :card/x 50.0 :card/y 50.0})))))

(defn svg-zones []
  [:svg {:class "absolute inset-0 w-full h-full pointer-events-none" :viewBox "0 0 100 100" :preserveAspectRatio "none"}
   [:ellipse {:cx "26" :cy "26" :rx "24" :ry "24" :fill "rgba(244,63,94,0.12)"}]
   [:ellipse {:cx "74" :cy "26" :rx "24" :ry "24" :fill "rgba(16,185,129,0.15)"}]
   [:ellipse {:cx "26" :cy "74" :rx "24" :ry "24" :fill "rgba(245,158,11,0.10)"}]
   [:ellipse {:cx "74" :cy "74" :rx "24" :ry "24" :fill "rgba(14,165,233,0.13)"}]
   [:line {:x1 "50" :y1 "0" :x2 "50" :y2 "100" :stroke "#334155" :stroke-width "0.3" :stroke-dasharray "1,1"}]
   [:line {:x1 "0" :y1 "50" :x2 "100" :y2 "50" :stroke "#334155" :stroke-width "0.3" :stroke-dasharray "1,1"}]])

(defn zone-labels []
  [:div {:class "absolute inset-0 pointer-events-none text-[11px] font-semibold uppercase tracking-wider"}
   [:div {:class "absolute top-3 left-4 text-rose-400/80"} "Ловушка (Гипотеза + Свой код)"]
   [:div {:class "absolute top-3 right-4 text-emerald-400/90"} "Главный фокус (Инвариант + Ядро)"]
   [:div {:class "absolute bottom-3 left-4 text-amber-400/70"} "Песочница (Временное + Готовое)"]
   [:div {:class "absolute bottom-3 right-4 text-sky-400/90"} "Автопилот (Инвариант + Агенты)"]])

(defn card-node [{:card/keys [id title x y]} selected?]
  (let [{:keys [bg badge]} (zone-meta x y)]
    [:div {:key id :data-id id :replicant/on-mount mount-drag
           :style {:left (str x "%") :top (str (- 100 y) "%")}
           :class (str "absolute -translate-x-1/2 -translate-y-1/2 px-3 py-1.5 rounded-lg border backdrop-blur-md cursor-grab active:cursor-grabbing select-none shadow-lg transition-shadow "
                       bg (when selected? " ring-2 ring-white scale-105 z-20"))}
     [:div {:class "text-xs font-medium text-slate-100 whitespace-nowrap"} title]
     [:div {:class (str "text-[10px] font-mono " badge)} (str "X:" (int x) " Y:" (int y))]]))

(defn canvas-view [{:keys [cards selected-id]}]
  [:div {:class "relative w-full h-[540px] bg-slate-900/90 border border-slate-800 rounded-2xl overflow-hidden shadow-2xl"}
   (svg-zones)
   (zone-labels)
   (for [c cards] (card-node c (= (:card/id c) selected-id)))])

(defn sidebar-view [{:keys [cards selected-id draft-title draft-note export-fmt]}]
  (let [sel (first (filter #(= (:card/id %) selected-id) cards))
        zm  (when sel (zone-meta (:card/x sel) (:card/y sel)))]
    [:div {:class "flex flex-col gap-4"}
     [:div {:class "p-4 bg-slate-900 border border-slate-800 rounded-xl flex flex-col gap-2"}
      [:div {:class "text-xs font-semibold uppercase text-slate-400"} "Новый модуль / идея"]
      [:input {:value draft-title :placeholder "Название модуля..." :on {:input [:set-title :event/target.value]}
               :class "px-3 py-2 bg-slate-950 border border-slate-700 rounded-lg text-sm focus:outline-none focus:border-emerald-500"}]
      [:input {:value draft-note :placeholder "Заметка для ИИ-агента..." :on {:input [:set-note :event/target.value]}
               :class "px-3 py-2 bg-slate-950 border border-slate-700 rounded-lg text-sm focus:outline-none focus:border-emerald-500"}]
      [:button {:on {:click [:add]} :class "mt-1 py-2 bg-emerald-600 hover:bg-emerald-500 text-white text-sm font-medium rounded-lg"} "Добавить на радар"]]
     (when sel
       [:div {:class "p-4 bg-slate-900 border border-slate-800 rounded-xl flex flex-col gap-2"}
        [:div {:class "flex justify-between items-start"}
         [:div {:class "font-semibold text-sm"} (:card/title sel)]
         [:button {:on {:click [:delete (:card/id sel)]} :class "text-xs text-rose-400 hover:text-rose-300"} "Удалить"]]
        [:div {:class (str "text-xs font-medium " (:badge zm))} (:title zm)]
        [:div {:class "text-xs text-slate-300"} (:rule zm)]
        (when (seq (:card/note sel)) [:div {:class "text-xs text-slate-400 italic"} (:card/note sel)])])
     [:div {:class "p-4 bg-slate-900 border border-slate-800 rounded-xl flex gap-2"}
      [:select {:value export-fmt :on {:change [:set-fmt :event/target.value]} :class "px-2 py-2 bg-slate-950 border border-slate-700 rounded-lg text-xs"}
       [:option {:value "edn"} "EDN"] [:option {:value "json"} "JSON"]]
      [:button {:on {:click [:export]} :class "flex-1 py-2 bg-slate-800 hover:bg-slate-700 text-xs font-medium rounded-lg"} "Копировать снимок для ИИ"]]]))

(defn root-view [s]
  [:div {:class "max-w-7xl mx-auto p-6 flex flex-col gap-4"}
   [:div {:class "flex justify-between items-center"}
    [:div [:h1 {:class "text-xl font-bold tracking-tight"} "Drift Lens"]
     [:p {:class "text-xs text-slate-400"} "Ось X: Гипотеза → Инвариант | Ось Y: Отдать агентам → Строить самому"]]
    (when-let [t (:toast s)] [:div {:class "px-3 py-1.5 bg-emerald-500/20 border border-emerald-500/40 text-emerald-300 text-xs rounded-lg"} t])]
   [:div {:class "grid grid-cols-1 lg:grid-cols-4 gap-6"}
    [:div {:class "lg:col-span-3"} (canvas-view s)]
    [:div {:class "lg:col-span-1"} (sidebar-view s)]]])

(r/set-dispatch! dispatch!)
(add-watch state :render (fn [_ _ _ s] (r/render (js/document.getElementById "app") (root-view s))))
(fetch-cards!)
