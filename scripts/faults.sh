#!/usr/bin/env bash
# Inject faults into the shop cluster and log when each one happened.
set -euo pipefail

LOG=results/fault-log.csv
mkdir -p results
[ -f "$LOG" ] || echo "timestamp,event,detail" > "$LOG"
log() { echo "$(date +%Y-%m-%dT%H:%M:%S),$1,$2" | tee -a "$LOG"; }

case "${1:-}" in
  pod-kill)  kubectl delete pod -l app="${2:-product}" --wait=false
             log inject "pod-kill ${2:-product}" ;;
  down)      kubectl scale deployment/product --replicas=0
             log inject "product down" ;;
  latency)   kubectl set env deployment/product CHAOS_LATENCY="${2:-3000}"
             log inject "latency ${2:-3000}ms" ;;
  errors)    kubectl set env deployment/product CHAOS_ERRORS="${2:-0.3}"
             log inject "errors ${2:-0.3}" ;;
  breaking)  kubectl set image deployment/product product="product-service:${2:?give the 2.0.0 image tag}"
             log inject "breaking deploy ${2}" ;;
  recovered) log recovered "${2:-}" ;;
  *) echo "usage: $0 {pod-kill [app] | down | latency [ms] | errors [rate] | breaking <tag> | recovered [note]}"
     exit 1 ;;
esac