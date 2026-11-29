all: build

.PHONY: test
test:
	start-database
	clj -X:test

.PHONY: build
build:
	clojure -T:build uber
