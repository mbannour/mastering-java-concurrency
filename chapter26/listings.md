# Chapter 26 — Architecture Evaluation, Production Deployment and the Concurrency Engineering Reference

Every command and transcript of this edition's chapter, in book order, cleaned of PDF artifacts. The chapter prints no Java listing. The two tables are the book's recordings (this edition's, on a shared two-processor machine); `scripts/record-chapter26.sh` produces this machine's in `steps/transcripts/`.

## Compiling and running the comparison (book page 356)

```text
javac -d out source/*.java
javac -cp out -d out chapter26/steps/*.java
scripts/record-chapter26.sh
```

## Five servers, one request: HealthLoad (book page 356)

```text
$ # for each server, in its own JVM:  java -cp out <Server> 8080 &  java -cp out HealthLoad <label>
16 clients x 50 requests, three trials
                     goodput, requests/s       median    failed
server            lowest  median highest   p99 ms    requests
platform pool       2269    3322    5343       22.3   0
selector            2125    4730    5938        9.5   0
reactor             2318    4252    5618       11.5   0
completion          1904    3532    4845       13.0   0
virtual threads     2173    4001    5226       12.1   0
```

## A hundred silent connections, then one health check (book page 357)

```text
$ # for each server:  java -cp out IdleClients 100 &   then   curl http://127.0.0.1:8080/health   and   jcmd <pid> Thread.print | grep -c '^"'
100 silent connections held open, then one health check
server            health check answered   platform threads in the JVM
platform pool     200 after 1.9 s         27
selector          200 after 0.0 s         19
reactor           200 after 0.0 s         19
completion        200 after 0.0 s         22
virtual threads   200 after 0.0 s         26
```

## Diagnostic commands — reader exercises, not executed for this edition (book page 360)

```text
jcmd -l
jcmd PID Thread.dump_to_file -format=json threads.json
jcmd PID JFR.start name=incident settings=profile duration=60s filename=incident.jfr
jfr summary incident.jfr
```
