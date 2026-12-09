(ns client-regression
  (:require [clojure.test :refer :all]
            [nrepl.core :as repl]))

;; Run with Leiningen's bundled client, in a different JVM from the server.
(def port (Integer/parseInt (first *command-line-args*)))
(defn connect [] (repl/connect :host "127.0.0.1" :port port))
(defn request [client message]
  (let [responses (doall (repl/message client message))]
    (is (some #(some #{"done"} (:status %)) responses) (pr-str responses))
    responses))
(defn clone-session [client]
  (or (:new-session (first (request client {:op "clone"})))
      (throw (Exception. "Missing cloned session"))))
(defn evaluate [client session code]
  (request client {:op "eval" :session session :code code}))
(defn values [responses] (doall (repl/response-values responses)))

(deftest output-errors-and-recovery
  (with-open [conn (connect)]
    (let [client (repl/client conn 5000) session (clone-session client)]
      (try
        (let [result (evaluate client session
                       "(do (println \"stdout café\") (binding [*out* *err*] (println \"stderr Ω\")) 42)")]
          (is (= '(42) (values result)))
          (is (= "stdout café\n" (apply str (keep :out result))))
          (is (= "stderr Ω\n" (apply str (keep :err result)))))
        (doseq [code ["(/ 1 0)" "(missing-function)"]]
          (let [result (evaluate client session code)]
            (is (some #(some #{"eval-error"} (:status %)) result))
            (is (seq (apply str (keep :err result)))))
          (is (= '(42) (values (evaluate client session "(+ 40 2)")))))
        (finally (request client {:op "close" :session session}))))))

(deftest sessions-have-independent-bindings
  (with-open [conn (connect)]
    (let [client (repl/client conn 5000)
          first-session (clone-session client) second-session (clone-session client)]
      (try
        (is (not= first-session second-session))
        (evaluate client first-session "(set! *print-length* 1)")
        (is (= '(1) (values (evaluate client first-session "*print-length*"))))
        (is (= '(nil) (values (evaluate client second-session "*print-length*"))))
        (evaluate client second-session "(set! *print-length* 2)")
        (is (= '(1) (values (evaluate client first-session "*print-length*"))))
        (is (= '(2) (values (evaluate client second-session "*print-length*"))))
        (finally
          (request client {:op "close" :session first-session})
          (request client {:op "close" :session second-session}))))))

(deftest disconnect-reconnect-and-close
  (let [session (with-open [conn (connect)]
                  (let [client (repl/client conn 5000) session (clone-session client)]
                    (evaluate client session "(set! *print-length* 7)")
                    session))]
    (with-open [conn (connect)]
      (let [client (repl/client conn 5000)]
        (try
          (is (= '(7) (values (evaluate client session "*print-length*"))))
          (is (= '("from-installed-jar")
                 (values (evaluate client session
                           "(.getObj net.matlux.NreplServer/instance \"consumer-value\")"))))
          (finally (request client {:op "close" :session session})))
        (let [result (evaluate client session "42")]
          (is (some #(some #{"unknown-session"} (:status %)) result)))
        (let [fresh (clone-session client)]
          (try (is (= '(42) (values (evaluate client fresh "(+ 40 2)"))))
               (finally (request client {:op "close" :session fresh}))))))))

(let [result (run-tests 'client-regression)]
  (shutdown-agents)
  (System/exit (if (zero? (+ (:fail result) (:error result))) 0 1)))
