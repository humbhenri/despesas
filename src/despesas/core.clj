(ns despesas.core
  (:gen-class)
  (:require [despesas.config :as config]
            [com.stuartsierra.component :as component]
            [despesas.components.api :as api]
            [despesas.components.memory-state :as memory-state]
            [next.jdbc :as jdbc]
            [next.jdbc.connection :as connection]
            [clojure.tools.logging :as log])
  (:import (com.zaxxer.hikari HikariDataSource)))

(defn migrate-db [ds]
  (.migrate
   (.. (org.flywaydb.core.Flyway/configure)
       (dataSource ds)
       (locations (into-array String ["classpath:database/migrations"]))
       (table "schema_version")
       (load))))

(defn new-datasource-component [config]
  (let [[host port database user password] (-> config :db (select-keys [:host :port :database :user :password]) vals)
        db-spec {:jdbcUrl (str "jdbc:postgresql://" host ":" port "/" database)
                 :username user
                 :password password}]
    (connection/component HikariDataSource
                          (assoc db-spec :init-fn
                                 (fn [ds]
                                   (log/info "Database init")
                                   (migrate-db ds))))))

(defn api-system [config]
  (component/system-map
   :memory-state-component (memory-state/new-memory-state-component config)
   :data-source (new-datasource-component config)
   :api-component (component/using (api/new-api-component config) [:memory-state-component :data-source])))

(defn -main []
  (let [config (config/read-config)
        system (-> config
                   (api-system)
                   (component/start-system))]
    (log/info "Starting system at port " (-> config :server :port))
    (.addShutdownHook
     (Runtime/getRuntime)
     (new Thread #(component/stop-system system)))))
