#!/usr/bin/env bash
# Runs the update speed matrix of the update pipeline design (section 10) on one device.
# Needs ANDROID_SERIAL. Builds the sample server and the release-like sample app, installs the app, runs every
# case three times (still, then scripted swipes) and prints the median of the runs. Removes the app when done.
# NETWORK_DELAY_MS makes the server hold every message that long in each direction. Without it, the script takes
# SSRCOMPOSE_SAMPLE_DELAY_MS, the setting of the server.
# MEMORY_ONLY=1 keeps nothing per frame or tick, so frame times and latencies print as n/a.
# SC-018: CASES="rows-16 rows-1000" STILL_SECONDS=600 MEMORY_ONLY=1. The script prints the memory of each run and no
# verdict: it runs the bench build, and the kernel's count of the peak can be off.
# The server does not register rows-16 yet, so add that screen before this run.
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
readonly NETWORK_DELAY_MS="${NETWORK_DELAY_MS:-${SSRCOMPOSE_SAMPLE_DELAY_MS:-0}}"
readonly MEMORY_ONLY="${MEMORY_ONLY:-0}"
[[ "${MEMORY_ONLY}" == [01] ]] || { echo "MEMORY_ONLY must be 0 or 1" >&2; exit 1; }
readonly CASES="${CASES:-home-1000 home-100 rows-1000 rows-100 rows-0 nodes-1000 nodes-100}"
readonly OUT="${OUT:-${ROOT}/samples/build/update-matrix}"
readonly PHASE_TIMEOUT_SECONDS=$((STILL_SECONDS + SCROLL_SECONDS + 240))
readonly PHASES=" warming still still-ended scroll scroll-ended done "
readonly SWIPE_MILLIS=400
readonly SWIPE_GAP_SECONDS=1.6
readonly COLUMN_WIDTH=14
readonly COLUMNS="frames over16 over33 frameP50 frameP95 frameMax changeP50 changeP95 received shown heapEndMb heapPeakMb gcCount gcMillis bytesReceived"
readonly ADDED_COLUMNS="nativePeakMb totalPssMb firstScreenMs rssHighWaterStartMb rssHighWaterMb longestGapMs"
readonly SERVER_CPU_COLUMN="serverCpuMs/shown"
readonly MEMORY_COLUMNS="rssHighWaterStartKiB rssHighWaterKiB rssReadGapKiB longestGapMs"

server_pid=""
dead_runs=0
readonly SERVER_START_TIMEOUT_SECONDS=120

device() { adb -s "${ANDROID_SERIAL}" "$@"; }

device_property() { device shell getprop "$1" | tr -d '\r'; }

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

phase_of() { device shell cat "${FILES_DIR}/$1.status" 2>/dev/null | tr -d '\r' || true; }

wait_for_phase() {
  local label=$1 phase=$2 waited=0 current
  until current=$(phase_of "${label}"); [[ "${current}" == "${phase}" ]]; do
    [[ -z "${current}" || "${PHASES#* "${phase}" }" != *"${current} "* ]] ||
      { echo "${label} was past ${phase} before it was seen" >&2; return 1; }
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
  local end=$((SECONDS + SCROLL_SECONDS)) from=700 to=1700
  { swipe 1700 700 && [[ "$(phase_of "$1")" == scroll ]]; } || { echo "$1 had no swipe while scrolling" >&2; return 1; }
  sleep "${SWIPE_GAP_SECONDS}"
  while [[ "${SECONDS}" -lt "${end}" && ! "$(phase_of "$1")" =~ ^(scroll-ended|done)$ ]]; do
    swipe "${from}" "${to}" || return 1
    sleep "${SWIPE_GAP_SECONDS}"
    read -r from to <<<"${to} ${from}"
  done
}

run_once() {
  local label="$1-r$2"
  if ! run_still_phase "$1" "${label}"; then
    rm -f "${OUT}/${label}".*
    count_dead_run "${label}" still
  elif ! run_scroll_phase "${label}"; then
    rm -f "${OUT}/${label}.scroll.gfxinfo"
    count_dead_run "${label}" scroll
  fi
}

count_dead_run() {
  dead_runs=$((dead_runs + 1))
  echo "Run $1 did not finish its $2 phase" >&2
}

copy_record() {
  local label=$1 phase=$2 record
  record=$(device shell cat "${FILES_DIR}/${label}.result" | tr -d '\r' | grep "^phase=${phase} ") ||
    { echo "${label} has no ${phase} record" >&2; return 1; }
  echo "${record}" >>"${OUT}/${label}.result"
}

run_still_phase() {
  local case_name=$1 label=$2
  device shell am force-stop "${PACKAGE}" || return 1
  device shell rm -f "${FILES_DIR}/${label}.*" || return 1
  device shell input keyevent KEYCODE_WAKEUP || return 1
  device shell dumpsys gfxinfo "${PACKAGE}" reset >/dev/null || return 1
  device shell am start -n "${PACKAGE}/${ACTIVITY}" --es screen "${case_name}" --ez benchmark true \
    --es label "${label}" --ei stillSeconds "${STILL_SECONDS}" --ei scrollSeconds "${SCROLL_SECONDS}" \
    --ez memoryOnly "$([[ "${MEMORY_ONLY}" == 1 ]] && echo true || echo false)" >/dev/null || return 1
  local cpu_start cpu_end="" still_frames=""
  if wait_for_phase "${label}" still && cpu_start=$(server_cpu_millis) && wait_for_phase "${label}" still-ended; then
    cpu_end=$(server_cpu_millis) || cpu_end=""
    device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.still.gfxinfo" && still_frames=saved
  fi
  [[ -n "${still_frames}" ]] ||
    { rm -f "${OUT}/${label}.still.gfxinfo"; echo "Could not save the still frame times of ${label}" >&2; }
  wait_for_phase "${label}" scroll || true
  copy_record "${label}" still || return 1
  [[ -z "${cpu_end}" ]] || echo "serverCpuMillis=$((cpu_end - cpu_start))" >"${OUT}/${label}.server" ||
    { rm -f "${OUT}/${label}.server"; echo "Could not save the server CPU of ${label}" >&2; }
}

run_scroll_phase() {
  local label=$1
  [[ "$(phase_of "${label}")" == scroll ]] || return 1
  device shell dumpsys gfxinfo "${PACKAGE}" reset >/dev/null || return 1
  scripted_swipes "${label}" || return 1
  wait_for_phase "${label}" "done" || return 1
  server_cpu_millis >/dev/null || { echo "The sample server stopped in ${label}" >&2; return 1; }
  device shell dumpsys gfxinfo "${PACKAGE}" framestats >"${OUT}/${label}.scroll.gfxinfo" || return 1
  copy_record "${label}" scroll
}

figure_in() {
  local file=$1 phase=$2 key=$3
  grep "^phase=${phase} " "${file}" | tr ' ' '\n' | sed -n "s/^${key}=//p"
}

values_of() {
  local case_name=$1 phase=$2 key=$3
  for file in "${OUT}/${case_name}"-r*.result; do
    [[ -f "${file}" ]] || continue
    figure_in "${file}" "${phase}" "${key}"
  done
}

runs_with() { echo "$(values_of "$1" "$2" frames | wc -l | tr -d ' ')/${RUNS}"; }

median_of() {
  sort -g | awk '
    $1 == "n/a" { missing = 1 }
    { v[NR] = $1 }
    END { if (missing) print "n/a"; else if (NR) print v[int((NR + 1) / 2)]; else print "died" }'
}

server_cpu_per_shown() {
  local case_name=$1 file
  for file in "${OUT}/${case_name}"-r*.result; do
    [[ -f "${file}" ]] || continue
    [[ -f "${file%.result}.server" ]] || { echo "n/a"; continue; }
    awk -F= -v shown="$(figure_in "${file}" still shown)" \
      '/^serverCpuMillis=/ { print (shown > 0 ? sprintf("%.0f", $2 / shown) : "n/a") }' "${file%.result}.server"
  done | median_of
}

print_figures() {
  local case_name=$1 phase=$2 columns=$3
  for column in ${columns}; do
    printf '%*s' "$(width_of "${column}")" "$(values_of "${case_name}" "${phase}" "${column}" | median_of)"
  done
}

print_headings() { for column in $1; do printf '%*s' "$(width_of "${column}")" "${column}"; done; }

width_of() { echo $((${#1} < COLUMN_WIDTH ? COLUMN_WIDTH : ${#1} + 1)); }

print_table() {
  local phase=$1
  echo
  local seconds=${STILL_SECONDS}
  [[ "${phase}" == still ]] || seconds=${SCROLL_SECONDS}
  local mode=""
  [[ "${MEMORY_ONLY}" != 1 ]] || mode=", memory only"
  echo "== ${phase}: median of the runs that finished, ${seconds} s, ${NETWORK_DELAY_MS} ms delay each way${mode} =="
  printf '%-12s%6s' case runs
  print_headings "${COLUMNS}"
  [[ "${phase}" != still ]] || print_headings "${SERVER_CPU_COLUMN}"
  print_headings "${ADDED_COLUMNS}"
  echo
  for case_name in ${CASES}; do
    printf '%-12s%6s' "${case_name}" "$(runs_with "${case_name}" "${phase}")"
    print_figures "${case_name}" "${phase}" "${COLUMNS}"
    [[ "${phase}" != still ]] || printf '%*s' "$(width_of "${SERVER_CPU_COLUMN}")" "$(server_cpu_per_shown "${case_name}")"
    print_figures "${case_name}" "${phase}" "${ADDED_COLUMNS}"
    echo
  done
}

print_memory_of_run() {
  local label=$1 figure
  printf '%-16s' "${label}"
  for column in ${MEMORY_COLUMNS}; do
    figure=$(figure_in "${OUT}/${label}.result" still "${column}" 2>/dev/null || true)
    printf '%*s' "$(width_of "${column}")" "${figure:-died}"
  done
  echo
}

print_memory_of_each_run() {
  printf '\n== still: memory of each run ==\n%-16s' run
  print_headings "${MEMORY_COLUMNS}"
  echo
  for case_name in ${CASES}; do
    for run in $(seq "${RUNS}"); do
      print_memory_of_run "${case_name}-r${run}"
    done
  done
}

require_device() {
  [[ "$(adb -s "${ANDROID_SERIAL}" get-state 2>/dev/null)" == "device" ]] ||
    { echo "Device ${ANDROID_SERIAL} is not connected and ready" >&2; exit 1; }
}

main() {
  require_device
  mkdir -p "${OUT}"
  rm -f "${OUT}"/*.result "${OUT}"/*.server "${OUT}"/*.gfxinfo
  build_and_install
  start_server
  for case_name in ${CASES}; do
    for run in $(seq "${RUNS}"); do
      run_once "${case_name}" "${run}"
    done
  done
  echo "Device: $(device_property ro.product.model), Android $(device_property ro.build.version.release), bench build"
  print_table still
  print_table scroll
  print_memory_of_each_run
  echo
  echo "heapPeakMb and nativePeakMb are sampled every half second, so they can miss a shorter peak."
  echo "rssHighWaterMb is the most resident memory since the app started, as the kernel counts it. That count can be off."
  echo "rssReadGapKiB is how far the kernel's count and the sum over the mappings were apart after the phase."
  echo "n/a means that at least one run did not measure the figure."
  echo "${SERVER_CPU_COLUMN} is this computer over adb reverse, not comparable to the laptop number."
  echo "Not measured here: updates waiting on the device or held back by the server, main thread time per update, Wi-Fi."
  [[ "${dead_runs}" -eq 0 ]] || { echo "${dead_runs} run(s) did not finish" >&2; exit 1; }
}

main "$@"
