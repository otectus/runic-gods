"""Stream JFR text events with bounded memory; report samples, never exact timings."""
import argparse
from collections import Counter
import json
from pathlib import Path
import re
import subprocess


def summarize(recording, jfr):
    # JSON repeats deeply nested class-loader metadata in each frame and can
    # expand a small recording into gigabytes. Text events are streamed one by one.
    process = subprocess.Popen([jfr, 'print', '--stack-depth', '64', '--events',
        'jdk.ExecutionSample,jdk.ObjectAllocationSample,jdk.GarbageCollection', str(recording)],
        stdout=subprocess.PIPE, text=True, encoding='utf-8')
    kinds, cpu, allocations, types, mod_samples = (Counter() for _ in range(5))
    gc, kind, values, nearest = [], None, {}, None
    for line in process.stdout:
        line = line.strip()
        if line.startswith('jdk.') and line.endswith(' {'):
            kind, values, nearest = line[:-2], {}, None
        elif line == '}' and kind:
            kinds[kind] += 1
            if kind == 'jdk.GarbageCollection':
                gc.append({key: values.get(key) for key in ('startTime','duration','name','cause','sumOfPauses')})
            elif nearest:
                mod_samples[kind] += 1
                if kind == 'jdk.ExecutionSample':
                    cpu[nearest] += 1
                elif kind == 'jdk.ObjectAllocationSample':
                    match = re.fullmatch(r'([\d.]+)\s*(B|bytes|kB|MB|GB)', values.get('weight',''))
                    if match:
                        weight = float(match[1]) * {'B':1,'bytes':1,'kB':1024,'MB':1024**2,'GB':1024**3}[match[2]]
                        allocations[nearest] += round(weight)
                        types[values.get('objectClass','?').split(' (')[0]] += round(weight)
            kind = None
        elif kind:
            if ' = ' in line:
                key, value = line.split(' = ',1)
                values[key] = value.strip('"')
            if nearest is None and line.startswith('com.otectus.runic_gods.') and '.gametest.' not in line:
                nearest = line.split('(')[0]
    if process.wait() != 0:
        raise RuntimeError('JDK jfr print failed')
    return {
        'recording': recording.name,
        'scope': 'Entire dedicated GameTest JVM, including startup and fixtures; nearest non-fixture Runic Gods frame, not self time.',
        'limits': 'Allocation weights are statistical estimates, rounded by JFR text output, not exact bytes/counts. CPU samples are not method durations. No before/after speedup is established.',
        'selected_event_counts': dict(kinds),
        'events_with_runic_frame': dict(mod_samples),
        'cpu_samples_by_nearest_runic_frame': cpu.most_common(20),
        'sampled_allocation_weight_bytes_by_nearest_runic_frame': allocations.most_common(20),
        'sampled_allocation_weight_bytes_by_type_with_runic_frame': types.most_common(20),
        'garbage_collections': gc,
    }


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('recording', type=Path)
    parser.add_argument('--jfr', default='jfr', help='JDK jfr executable')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    report = summarize(args.recording, args.jfr)
    args.output.write_text(json.dumps(report, indent=2)+'\n', encoding='utf-8')
    print(json.dumps({'events':report['selected_event_counts'], 'with_runic_frame':report['events_with_runic_frame']}))
