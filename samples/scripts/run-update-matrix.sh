#!/usr/bin/env bash
# Runs the update speed matrix of the update pipeline design (section 10) on one device.
# Needs ANDROID_SERIAL. Builds the sample server and the release-like sample app, installs the app, runs every
# case three times (still, then scripted swipes) and prints the median of the runs. Removes the app when done.
# NETWORK_DELAY_MS makes the server hold every message that long in each direction.
# MEMORY_ONLY=1 keeps nothing per frame or tick, so frame times and latencies print as n/a.
# SC-018: CASES="rows-16 rows-1000" STILL_SECONDS=600 MEMORY_ONLY=1 (rows-16 needs pull request #479). The verdict is
# printed below the tables. It is PASS, FAIL, NOT PROVEN or not measured only for a run that qualifies: STILL_SECONDS
# of 600 or more, MEMORY_ONLY=1, no network delay, RUNS of 3 or more, no dead run, in the still phase of both cases
# never more than 10 s without a change on the screen, on a Moto G6 with Android 9. PASS and FAIL also need the reading
# error of the peaks to leave the answer as it is.
set -euo pipefail

: "${ANDROID_SERIAL:?Set ANDROID_SERIAL to the device serial}"

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
readonly ROOT
readonly PACKAGE="dev.tonholo.ssrcompose.samples.app.bench"
readonly ACTIVITY="dev.tonholo.ssrcompose.samples.app.BenchmarkActivity"
readonly FILES_DIR="/sdcard/Android/data/${PACKAGE}/files"
readonly SERVER_BIN="${ROOT}/samples/server/build/install/sample-server/bin/sample-server"
readonly SERVER_PORT=8788
readonly SERVER_URL="ws://127.0.0.1:${SERVER_PORT}"
readonly RUNS="${RUNS:-3}"
readonly STILL_SECONDS="${STILL_SECONDS:-60}"
readonly SCROLL_SECONDS="${SCROLL_SECONDS:-30}"
readonly NETWORK_DELAY_MS="${NETWORK_DELAY_MS:-0}"
readonly MEMORY_ONLY="${MEMORY_ONLY:-0}"
readonly CASES="${CASES:-home-1000 home-100 rows-1000 rows-100 rows-0 nodes-1000 nodes-100}"
readonly OUT="${OUT:-${ROOT}/samples/build/update-matrix}"
readonly PHASE_TIMEOUT_SECONDS=$((STILL_SECONDS + SCROLL_SECONDS + 240))
readonly SWIPE_MILLIS=400
readonly SWIPE_GAP_SECONDS=1.6
readonly COLUMN_WIDTH=14
readonly COLUMNS="frames over16 over33 frameP50 frameP95 frameMax changeP50 changeP95 received shown heapEndMb heapPeakMb gcCount gcMillis bytesReceived"
readonly ADDED_COLUMNS="nativePeakMb totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb longestGapMs"
readonly SERVER_CPU_COLUMN="serverCpuMs/shown"
readonly SERVER_CPU_WIDTH=19
readonly FAST_CASE="rows-16"
readonly BASELINE_CASE="rows-1000"
readonly MOST_ADDED_MEMORY_KIB=$((16 * 1024))
readonly LEAST_STILL_SECONDS=600
readonly LEAST_RUNS=3
readonly MOST_STILL_GAP_MS=10000
readonly REFERENCE_MODEL="moto g(6)"
readonly REFERENCE_ANDROID="9"

server_pid=""
dead_runs=0
device_model="" device_android=""
readonly SERVER_START_TIMEOUT_SECONDS=120

device() { adb -s "${ANDROID_SERIAL}" "$@"; }

cleanup() {
  [[ -n "${server_pid}" ]] && kill "${server_pid}" 2>/dev/null || true
  device reverse --remove "tcp:${SERVER_PORT}" 2>/dev/null || true
  device shell am force-stop "${PACKAGE}" 2>/dev/null || true
  device uninstall "${PACKAGE}" >/dev/null 2>&1 || true
}
trap cleanup EXIT

build_and_install() {
  (cd "${ROOT}" && ./gradlew --no-daemon -p samples/server installDist)
  (cd "${ROOT}" && ./gradlew --no-daemon -p samples/app "-PssrComposeSampleServer=${SERVER_URL}" assembleCurrentBench)
  device install -r "${ROOT}/samples/app/build/outputs/apk/current/bench/sample-app-current-bench.apk"
  device shell cmd package compile -m speed -f "${PACKAGE}"
}

start_server() {
  SSRCOMPOSE_SAMPLE_HOST=127.0.0.1 SSRCOMPOSE_SAMPLE_PORT="${SERVER_PORT}" \
    SSRCOMPOSE_SAMPLE_DELAY_MS="${NETWORK_DELAY_MS}" "${SERVER_BIN}" >"${OUT}/server.log" 2>&1 &
  server_pid=$!
  device reverse "tcp:${SERVER_PORT}" "tcp:${SERVER_PORT}"
  local waited=0
  until grep -q "listening" "${OUT}/server.log"; do
    kill -0 "${server_pid}" 2>/dev/null || { echo "The sample server stopped, see ${OUT}/server.log" >&2; exit 1; }
    waited=$((waited + 1))
    [[ "${waited}" -le "${SERVER_START_TIMEOUT_SECONDS}" ]] || { echo "The sample server did not start in time" >&2; exit 1; }
    sleep 1
  done
}

cpu_time_millis() {
  awk '{
    time = $1
    days = 0
    if (index(time, "-")) {
      split(time, parts, "-")
      days = parts[1]
      time = parts[2]
    }
    fields = split(time, units, ":")
    seconds = 0
    for (i = 1; i <= fields; i++) seconds = seconds * 60 + units[i]
    printf "%d\n", (days * 86400 + seconds) * 1000
  }'
}

server_cpu_millis() {
  ps -o cputime= -p "${server_pid}" | cpu_time_millis
}

memory_only_extra() {
  if [[ "${MEMORY_ONLY}" == 1 ]]; then echo true; else echo false; fi
}

phase_of() { device shell cat "${FILES_DIR}/$1.status" 2>/dev/null | tr -d '\r' || true; }

wait_for_phase() {
  local label=$1 phase=$2 waited=0
  until [[ "$(phase_of "${label}")" == "${phase}" ]]; do
    device shell pidof "${PACKAGE}" >/dev/null || { echo "app died in ${label}" >&2; return 1; }
    waited=$((waited + 1))
    [[ "${waited}" -le "${PHASE_TIMEOUT_SECONDS}" ]] || { echo "timeout in ${label}" >&2; return 1; }
    sleep 1
  done
}

swipe() {
  local from=$1 to=$2
  device shell input swipe 540 "${from}" 540 "${to}" "${SWIPE_MILLIS}"
}

scripted_swipes() {
  local end=$((SECONDS + SCROLL_SECONDS))
  while [[ "${SECONDS}" -lt "${end}" ]]; do
    swipe 1700 700
    sleep "${SWIPE_GAP_SECONDS}"
    [[ "${SECONDS}" -lt "${end}" ]] || break
    swipe 700 1700
    sleep "${SWIPE_GAP_SECONDS}"
  done
}

run_once() {
  local label="$1-r$2"
  if ! run_phases "$@"; then
    rm -f "${OUT}/${label}".*
    dead_runs=$((dead_runs + 1))
    echo "Run $1 $2 did not finish" >&2
  fi
}

copy_result() {
  local label=$1
  device shell cat "${FILES_DIR}/${label}.result" | tr -d '\r' >"${OUT}/${label}.result" || return 1
  grep -q "^phase=still " "${OUT}/${label}.result" || { echo "${label} has no still record" >&2; return 1; }
  grep -q "^phase=scroll " "${OUT}/${label}.result" || { echo "${label} has no scroll record" >&2; return 1; }
}

run_phases() {
  local case_name=$1 run=$2
  local label="${case_name}-r${run}"
  device shell am force-stop "${PACKAGE}" || return 1
  device shell rm -f "${FILES_DIR}/${label}.*" || return 1
  device shell input keyevent KEYCODE_WAKEUP || return 1
  device shell dumpsys gfxinfo "${PACKAGE}" reset >/dev/null || return 1
  device shell am start -n "${PACKAGE}/${ACTIVITY}" --es screen "${case_name}" --ez benchmark true \
    --es label "${label}" --ei stillSeconds "${STILL_SECONDS}" --ei scrollSeconds "${SCROLL_SECONDS}" \
    --ez memoryOnly "$(memory_only_extra)" >/dev/null || return 1
  wait_for_phase "${label}" still || return 1
  local cpu_start cpu_end
  cpu_start=$(server_cpu_millis) || return 1
  wait_for_phase "${label}" scroll || return 1
  cpu_end=$(server_cpu_millis) || return 1
  device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.still.gfxinfo" || return 1
  device shell dumpsys gfxinfo "${PACKAGE}" reset >/dev/null || return 1
  scripted_swipes || return 1
  wait_for_phase "${label}" "done" || return 1
  device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.scroll.gfxinfo" || return 1
  copy_result "${label}" || return 1
  echo "serverCpuMillis=$((cpu_end - cpu_start))" >"${OUT}/${label}.server" || return 1
}

values_of() {
  local case_name=$1 phase=$2 key=$3
  for file in "${OUT}/${case_name}"-r*.result; do
    [[ -f "${file}" ]] || continue
    grep "^phase=${phase} " "${file}" | tr ' ' '\n' | sed -n "s/^${key}=//p"
  done
}

median_of() {
  sort -g | awk '
    $1 == "n/a" { missing = 1 }
    { v[NR] = $1 }
    END { if (missing) print "n/a"; else if (NR) print v[int((NR + 1) / 2)]; else print "died" }'
}

server_cpu_per_shown() {
  local case_name=$1
  paste -d' ' <(values_of "${case_name}" still shown) \
    <(for file in "${OUT}/${case_name}"-r*.server; do [[ -f "${file}" ]] && sed -n 's/^serverCpuMillis=//p' "${file}"; done) |
    awk '$1 > 0 { printf "%.0f\n", $2 / $1 }' | median_of
}

print_figures() {
  local case_name=$1 phase=$2 columns=$3
  for column in ${columns}; do
    printf '%*s' "$(width_of "${column}")" "$(values_of "${case_name}" "${phase}" "${column}" | median_of)"
  done
}

print_headings() {
  for column in $1; do printf '%*s' "$(width_of "${column}")" "${column}"; done
}

width_of() {
  local column=$1
  echo $((${#column} < COLUMN_WIDTH ? COLUMN_WIDTH : ${#column} + 1))
}

print_table() {
  local phase=$1
  echo
  local seconds=${STILL_SECONDS}
  [[ "${phase}" == still ]] || seconds=${SCROLL_SECONDS}
  local mode=""
  [[ "${MEMORY_ONLY}" != 1 ]] || mode=", memory only"
  echo "== ${phase}: median of ${RUNS} runs, ${seconds} s, ${NETWORK_DELAY_MS} ms delay each way${mode} =="
  printf '%-12s' case
  print_headings "${COLUMNS}"
  [[ "${phase}" != still ]] || printf '%*s' "${SERVER_CPU_WIDTH}" "${SERVER_CPU_COLUMN}"
  print_headings "${ADDED_COLUMNS}"
  echo
  for case_name in ${CASES}; do
    printf '%-12s' "${case_name}"
    print_figures "${case_name}" "${phase}" "${COLUMNS}"
    [[ "${phase}" != still ]] || printf '%*s' "${SERVER_CPU_WIDTH}" "$(server_cpu_per_shown "${case_name}")"
    print_figures "${case_name}" "${phase}" "${ADDED_COLUMNS}"
    echo
  done
}

# The high water mark of a run also holds the peak from before the phase. When it did not rise in the phase, the peak
# of the phase is at most the mark, so the mark alone proves no pass (baseline runs) and no failure (fast runs).
runs_with_an_earlier_peak() {
  paste -d' ' <(values_of "$1" still rssHighWaterStartKiB) <(values_of "$1" still rssHighWaterKiB) |
    awk '$1 == $2 { runs++ } END { print runs + 0 }'
}

still_records() {
  for case_name in "$@"; do cat "${OUT}/${case_name}"-r*.result 2>/dev/null || true; done | sed -n '/^phase=still /p'
}

runs_with_a_stopped_screen() {
  still_records "${FAST_CASE}" "${BASELINE_CASE}" | awk -v most="${MOST_STILL_GAP_MS}" '{
    stopped = 1
    for (i = 1; i <= NF; i++) if (split($i, pair, "=") == 2 && pair[1] == "longestGapMs") stopped = pair[2] > most
    runs += stopped
  } END { print runs + 0 }'
}

# The largest reading error of the still runs of a case, or n/a when one of them has none.
reading_error_of() {
  still_records "$1" | awk '{
    error = ""
    for (i = 1; i <= NF; i++) if (split($i, pair, "=") == 2 && pair[1] == "rssErrorKiB") error = pair[2]
    if (error !~ /^[0-9]+$/) missing = 1
    else if (error + 0 > largest) largest = error + 0
  } END { if (missing || !NR) print "n/a"; else print largest + 0 }'
}

reasons_against_a_verdict() {
  local reasons="" stopped
  [[ "${STILL_SECONDS}" -ge "${LEAST_STILL_SECONDS}" ]] ||
    reasons+="; the still phase was shorter than ${LEAST_STILL_SECONDS} s"
  [[ "${MEMORY_ONLY}" == 1 ]] || reasons+="; MEMORY_ONLY was not 1"
  [[ "${NETWORK_DELAY_MS}" == 0 ]] || reasons+="; there was a network delay"
  [[ "${RUNS}" -ge "${LEAST_RUNS}" ]] || reasons+="; there were fewer than ${LEAST_RUNS} runs of each case"
  [[ "${dead_runs}" -eq 0 ]] || reasons+="; ${dead_runs} run(s) died"
  stopped=$(runs_with_a_stopped_screen)
  [[ "${stopped}" -eq 0 ]] || reasons+="; the screen stopped changing in ${stopped} run(s)"
  local reference="${REFERENCE_MODEL}, Android ${REFERENCE_ANDROID}"
  local used="${device_model}, Android ${device_android}"
  [[ "${used}" == "${reference}" ]] || reasons+="; the device is ${used}, not ${reference}"
  echo "${reasons#; }"
}

print_memory_verdict() {
  [[ " ${CASES} " == *" ${FAST_CASE} "* && " ${CASES} " == *" ${BASELINE_CASE} "* ]] || return 0
  local fast baseline
  fast=$(values_of "${FAST_CASE}" still rssHighWaterKiB | median_of)
  baseline=$(values_of "${BASELINE_CASE}" still rssHighWaterKiB | median_of)
  echo
  awk -v fast="${fast}" -v baseline="${baseline}" -v most="${MOST_ADDED_MEMORY_KIB}" \
    -v fast_error="$(reading_error_of "${FAST_CASE}")" -v baseline_error="$(reading_error_of "${BASELINE_CASE}")" \
    -v early_fast="$(runs_with_an_earlier_peak "${FAST_CASE}")" \
    -v early_baseline="$(runs_with_an_earlier_peak "${BASELINE_CASE}")" \
    -v reasons="$(reasons_against_a_verdict)" 'BEGIN {
    measured = fast ~ /^[0-9]+$/ && baseline ~ /^[0-9]+$/
    added = measured ? fast - baseline : "n/a"
    measured = measured && fast_error ~ /^[0-9]+$/ && baseline_error ~ /^[0-9]+$/
    if (reasons != "") { printf "SC-018 memory: not a qualifying run (%s), %s KiB more\n", reasons, added; exit }
    if (!measured) { print "SC-018 memory: not measured"; exit }
    margin = fast_error + baseline_error
    near = added + margin > most && added - margin <= most
    early = added <= most ? early_baseline : early_fast
    verdict = near || early ? "NOT PROVEN" : (added <= most ? "PASS" : "FAIL")
    printf "SC-018 memory: %s, %d KiB more, at most %d allowed, reading error %d KiB\n", verdict, added, most, margin
    if (near) printf "The limit is within the reading error of %d KiB\n", margin
    if (early) printf "The peak came before the phase in %d run(s)\n", early
  }'
}

require_device() {
  [[ "$(adb -s "${ANDROID_SERIAL}" get-state 2>/dev/null)" == "device" ]] ||
    { echo "Device ${ANDROID_SERIAL} is not connected and ready" >&2; exit 1; }
}

require_memory_only_flag() {
  [[ "${MEMORY_ONLY}" == 0 || "${MEMORY_ONLY}" == 1 ]] || { echo "MEMORY_ONLY must be 0 or 1" >&2; exit 1; }
}

main() {
  require_memory_only_flag
  require_device
  device_model=$(device shell getprop ro.product.model | tr -d '\r')
  device_android=$(device shell getprop ro.build.version.release | tr -d '\r')
  mkdir -p "${OUT}"
  rm -f "${OUT}"/*.result "${OUT}"/*.server "${OUT}"/*.gfxinfo
  build_and_install
  start_server
  for case_name in ${CASES}; do
    for run in $(seq "${RUNS}"); do
      run_once "${case_name}" "${run}"
    done
  done
  echo "Device: ${device_model}, Android ${device_android}"
  print_table still
  print_table scroll
  print_memory_verdict
  echo
  echo "heapPeakMb and nativePeakMb are sampled every half second, so they can miss a shorter peak."
  echo "rssHighWaterMb is the most resident memory since the app started, as the kernel counts it. That count can be off."
  echo "n/a means that at least one run did not measure the figure."
  echo "${SERVER_CPU_COLUMN} is this computer over adb reverse, not comparable to the laptop number."
  echo "Not measured here: updates waiting on the device, updates the server holds back, main thread time per update," \
    "and Wi-Fi (the device reaches the server over adb reverse)."
  [[ "${dead_runs}" -eq 0 ]] || { echo "${dead_runs} run(s) did not finish" >&2; exit 1; }
}

main "$@"
