(ns despesas.html.root
  (:require [hiccup2.core :as h]
            [hiccup.page :as hp]
            [hiccup.element :as he]
            [clojure.string :as str]
            [next.jdbc :as jdbc]
            [next.jdbc.result-set :as rs]
            [honey.sql :as sql]
            [clojure.tools.logging :as log]
            [despesas.model :refer [validate-despesa]]
            [io.pedestal.http.route :as route])
  (:import [java.time LocalDateTime]
           [java.time.format DateTimeFormatterBuilder]
           [java.time.temporal ChronoField]
           [java.text NumberFormat]
           [java.util Locale]))

;; Tailwind classes
(defn tw
  [classes]
  (->> (flatten classes)
       (remove nil?)
       (map name)
       (sort)
       (str/join " ")))

(def tw-primary-button
  [:bg-blue-500 :hover:bg-blue-400 :text-white :font-bold :py-2 :px-4 :border-b-4 :border-blue-700 :hover:border-blue-500 :rounded])

(def tw-back-button
  [:text-black :font-bold :py-2 :px-4 :border-b-4 :rounded])

(def tw-cancel-button
  [:bg-red-500 :hover:bg-red-400 :text-white :font-bold :py-2 :px-4 :border-b-4 :border-red-700 :hover:border-red-500 :rounded])

(def tw-input
  [:bg-gray-200 :appearance-none :border-2 :border-gray-200 :rounded :py-2 :px-4 :text-gray-700 :leading-tight :focus:outline-none :focus:bg-white :focus:border-blue-500])

(defn- layout
  [body]
  [:head
   [:meta {:charset "utf-8"}]
   [:meta {:content "width=device-width, initial-scale=1.0" :name "viewport"}]
   [:title "Despesas | Home"]
   (hp/include-js
    "https://cdn.tailwindcss.com"
    "https://unpkg.com/htmx.org@1.9.4?plugins=forms"
    "https://cdn.jsdelivr.net/npm/sweetalert2@11")
   [:body
    [:div {:class "container mx-auto mt-10"}
     [:h1 {:class "text-2xl font-bold loading-7 mb-5 text-gray-900"}
      [:a {:href "/"}
       "Bem vindo às suas Despesas"]]
     body]]])

(defn ok
  [body]
  {:status 200
   :headers {"Content-Type" "text/html"}
   :body (->
          (h/html {:mode :html}
                  (hp/doctype :html5)
                  [:html {:lang "pt-br"} body])
          (str))})

(defn not-found []
  {:status 404
   :headers {"Content-Type" "text/html"}
   :body (-> (layout "Despesa não encontrada") (hp/html5))})

(defn redirect-root [flash]
  {:status 200 :headers {"HX-Redirect" "/"} :body "" :flash flash})

(def page-size 10)

(def parser
  (-> (DateTimeFormatterBuilder.)
      (.appendPattern "yyyy-MM-dd HH:mm:ss")
      (.appendFraction ChronoField/NANO_OF_SECOND 0 9 true)
      (.toFormatter)))

(def formatter
  (java.time.format.DateTimeFormatter/ofPattern "dd/MM/yyyy HH:mm"))

(defn format-date [date-str]
  (.format (LocalDateTime/parse date-str parser) formatter))

(defn format-money [value]
  (.format (NumberFormat/getCurrencyInstance
            (Locale/forLanguageTag "pt-BR"))
           (bigdec value)))

(defn get-despesas [page data-source]
  (let [query (-> {:select :*
                   :from [[:despesas :d]]
                   :order-by [[:d.created_at :desc]]
                   :offset (* page page-size)
                   :limit page-size}
                  (sql/format))
        despesas (-> (jdbc/execute! (data-source) query {:builder-fn rs/as-unqualified-lower-maps}))]
    despesas))

(defn get-despesa-by-id [id data-source]
  (let [query (-> {:select :*
                   :from [[:despesas :d]]
                   :where [:= id :d.id]}
                  (sql/format))
        despesas (-> (jdbc/execute-one! (data-source) query {:builder-fn rs/as-unqualified-lower-maps}))]
    despesas))

(defn loader [next-page]
  [:div.bg-red-100.p10
   {:hx-get (str "/view/despesas/items?page=" next-page)
    :hx-trigger "revealed"
    :hx-target "this"
    :hx-swap "outerHTML"}
   [:span (format "... loading page %s ..." next-page)]])

(defn item-component
  [{:keys [id
           content
           val
           created_at]}]
  [:article.p-6.even:bg-white.odd:bg-slate-100.sm:p-8.hover:scale-105.transition-transform.duration-200.cursor-pointer.text-right
   [:h2.break-all.text-lg.font-medium.sm:text-xl
    [:a.hover:underline
     {:href (str "/view/despesas/item/" id)}
     content]]
   [:p.mt-1.break-all.text-sm.text-gray-700
    (format-money val)]
   [:div.mt-4.text-xs.font-medium.text-gray-500
    (format-date (str created_at))]])

(defn view-despesas [despesas page flash]
  [:div
   (when flash
     [:div {:class (tw [:flex :items-center :bg-blue-500 :text-white :font-bold :px-4 :py-3])} flash])
   (when (= page 0)
     [:div.flex.justify-end
      [:a {:class (tw [tw-primary-button :mt-5 :mb-4])
           :href "/view/despesas/item/new"
           :title "Adiciona nova despesa"}
       "Adicionar"]])
   [:div.shadow-xl
    (map item-component despesas)
    (loader (inc page))]])

(defn view-despesas-detail-component [{:keys [id content val created_at]}]
  [:div {:class (tw [:p-5 :bg-slate-100])
         :hx-target "this"
         :hx-swap "outerHTML"}
   [:div {:class "mt-2 flex gap-2 items-center"}
    [:label "Item:"]
    [:span {:class (tw [:font-bold])} content]]
   [:div {:class "mt-2 flex gap-2 items-center"}
    [:label "Valor:"]
    [:span {:class (tw [:font-bold])} (format-money val)]]
   [:div {:class "mt-2 flex gap-2 items-center"}
    [:label "Data:"]
    [:span {:class (tw [:font-bold])} (format-date (str created_at))]]
   [:div {:class "mt-5 gap-2 flex"}
    [:button {:class (tw [tw-back-button])
              :hx-get "/"}
     "Voltar"]
    [:button {:class (tw [tw-primary-button])
              :hx-get (format "/view/despesas/item/%s/edit" id)}
     "Editar"]
    [:button {:type "button"
              :class (tw [tw-cancel-button])
              :hx-trigger "confirmed"
              :hx-delete (format "/view/despesas/item/%s/delete" id)
              :onClick "Swal.fire({title: 'Confirme', text: 'Realmente deletar?'}).then((result) => {if(result.isConfirmed) {htmx.trigger(this, 'confirmed')}})"}
     "Deletar"]]])

(defn despesa-edit-form
  [{:keys [id
           content
           val]}]
  (let [form-class (if (nil? id)
                     {:hx-post "/view/despesas/item/new"}
                     {:hx-put (format "/view/despesas/item/%s/edit" id)})
        cancel-target (if (nil? id) "/" (str "/view/despesas/item/" id))]
    [:form
     (merge form-class {:class (tw [:bg-slate-100 :p-5])
                        :hx-target "this"
                        :hx-swap "outerHTML"})
     [:div {:class "mt-2 flex gap-2 items-center"}
      [:label "Item:"]
      [:input {:class (tw [tw-input])
               :type "text"
               :name "content"
               :value content
               :required true}]]
     [:div {:class "mt-2 flex gap-2 items-center"}
      [:label "Valor:"]
      [:input {:class (tw [tw-input])
               :type "text"
               :name "val"
               :value val
               :required true}]]
     [:div {:class (tw [:flex :flex-row :gap-2 :mt-5])}
      [:button {:class (tw [tw-primary-button])} "Submit"]
      [:button {:hx-get cancel-target
                :hx-target "body"
                :class (tw [tw-cancel-button])} "Cancel"]]]))

(def html-root-handler
  {:name :html-root
   :enter (fn [{:keys [dependencies request] :as context}]
            (let [flash (:flash request)
                  initial-page 0
                  {:keys [data-source]} dependencies
                  despesas (get-despesas initial-page data-source)
                  response (-> [:div (view-despesas despesas initial-page flash)] (layout) (ok))]
              (log/info (format "flash = %s" flash))
              (assoc context :response response)))})

(def view-despesas-items-handler
  {:name :view-despesas-items
   :enter (fn [{:keys [dependencies] :as context}]
            (let [page (-> context :request :query-params :page parse-long)
                  {:keys [data-source]} dependencies
                  despesas (get-despesas page data-source)
                  response (-> (if (seq despesas) (view-despesas despesas page nil) "") (ok))]
              (log/info "despesas count:" (count despesas))
              (assoc context :response response)))})

(def view-despesa-item-handler
  {:name :view-despesas-items
   :enter (fn [{:keys [dependencies] :as context}]
            (let [{:keys [data-source]} dependencies
                  id (-> context :request :path-params :id (parse-uuid))
                  despesa (get-despesa-by-id id data-source)
                  response (if despesa (ok (layout (view-despesas-detail-component despesa))) (not-found))]
              (log/info "despesa found:" despesa)
              (assoc context :response response)))})

(def edit-despesa-item-handler
  {:name :edit-despesa-item
   :enter (fn [{:keys [dependencies] :as context}]
            (let [{:keys [data-source]} dependencies
                  id (-> context :request :path-params :id (parse-uuid))
                  despesa (get-despesa-by-id id data-source)
                  response (if despesa (ok (despesa-edit-form despesa)) (not-found))]
              (log/info "despesa found:" despesa)
              (assoc context :response response)))})

(def delete-despesa-item-handler
  {:name :delete-despesa-item
   :enter (fn [{:keys [dependencies] :as context}]
            (let [{:keys [data-source]} dependencies
                  id (-> context :request :path-params :id (parse-uuid))
                  query (->
                         {:delete-from :despesas :where [:= id :despesas.id]}
                         (sql/format))]
              (log/info "delete despesa with id:" id)
              (jdbc/execute! (data-source) query)
              (assoc context :response (redirect-root "Despesa deletada."))))})

(def update-despesa-item-handler
  {:name :update-despesa-item
   :enter (fn [{:keys [dependencies] :as context}]
            (let [{:keys [data-source]} dependencies
                  request (-> context :request)
                  id (-> request :path-params :id (parse-uuid))
                  {:keys [content val]} (:form-params request)
                  despesa {:content content :val (parse-double val)}
                  query (-> {:update :despesas
                             :set despesa
                             :where [:= id :despesas.id]}
                            (sql/format))]
              (validate-despesa despesa)
              (jdbc/execute! (data-source) query {:builder-fn rs/as-unqualified-lower-maps})
              (assoc context :response (redirect-root "Despesa atualizada."))))})

(def post-despesa-item-handler
  {:name :post-despesa-item
   :enter (fn [{:keys [dependencies] :as context}]
            (let [{:keys [data-source]} dependencies
                  request (-> context :request)
                  {:keys [content val]} (:form-params request)
                  despesa (-> {:content content :val (parse-double val)} (validate-despesa))
                  query (-> {:insert-into :despesas
                             :columns [:content :val]
                             :values [[content (:val despesa)]]
                             :returning :*}
                            (sql/format))
                  results (jdbc/execute! (data-source) query
                                         {:builder-fn rs/as-unqualified-lower-maps})]
              (assoc context :response (redirect-root "Despesa salva."))))})

(def add-despesa-item-handler
  {:name :add-despesa-item
   :enter (fn [{:keys [dependencies] :as context}]
            (let [response (-> (despesa-edit-form nil) (layout) (ok))]
              (assoc context :response response)))})
