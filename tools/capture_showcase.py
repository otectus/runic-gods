#!/usr/bin/env python3
"""Run the opt-in in-game showcase fixture and restore this checkout's dev settings.

Requires the existing checkout-local Gradle cache and a Hyprland desktop. Images
are native Screenshot.grab PNGs; this runner never composites or retouches them.
"""
import argparse
import datetime
import hashlib
import json
import os
from pathlib import Path
import shutil
import signal
import subprocess
import time


def digest(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--gods', default='all', help='all or comma-separated deity ids')
    parser.add_argument('--sections', default='bosses,weapons,gui,heroes')
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1]
    output = root / 'build/curseforge-showcase'
    stamp = datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
    run = output / 'runs' / stamp
    run.mkdir(parents=True, exist_ok=False)
    for folder in ('logs', 'tmp', 'screenshots', 'backup'):
        (run / folder).mkdir()
    gradle_home = root / 'build/vfx-review/gradle-home'
    if not gradle_home.is_dir():
        raise SystemExit('Expected the existing checkout-local build/vfx-review/gradle-home cache')
    if not shutil.which('hyprctl'):
        raise SystemExit('This capture runner requires Hyprland to set the native 1920x1080 window')
    world = 'rg_showcase_' + stamp.replace('-', '_')
    save = root / 'run/saves' / world
    if save.exists():
        raise SystemExit('Refusing to reuse an existing world: ' + str(save))
    settings = [root / 'run/options.txt', *sorted((root / 'run/config').rglob('*.toml'))]
    original = {}
    for path in settings:
        rel = path.relative_to(root / 'run')
        original[str(rel)] = digest(path) if path.exists() else None
        if path.exists():
            backup = run / 'backup' / rel
            backup.parent.mkdir(parents=True, exist_ok=True)
            shutil.copy2(path, backup)
    worlds_before = {p.name: digest(p / 'level.dat') for p in (root / 'run/saves').iterdir()
                     if p.is_dir() and (p / 'level.dat').is_file()}
    env = os.environ.copy()
    env.update(GRADLE_USER_HOME=str(gradle_home), TMPDIR=str(run / 'tmp'),
               XDG_CACHE_HOME=str(run / 'tmp/cache'), GRADLEW_QUIET_LOG_DIR=str(run / 'logs'))
    env['JAVA_TOOL_OPTIONS'] = ('-Djava.io.tmpdir=' + str(run / 'tmp')
        + ' -Djava.util.prefs.userRoot=' + str(run / 'tmp/prefs') + ' -XX:-UsePerfData'
        + ' -Drunic_gods.visual_acceptance=showcase -Drunic_gods.visual_acceptance.world=' + world
        + ' -Drunic_gods.showcase.gods=' + args.gods + ' -Drunic_gods.showcase.sections=' + args.sections)
    command = ['/home/otectus/Projects/.mcmod-tools/gradlew-quiet.sh', str(root), 'runClient', '--offline', '--no-daemon']
    record = {'world': world, 'gods': args.gods, 'sections': args.sections,
              'command': command, 'java_tool_options': env['JAVA_TOOL_OPTIONS'], 'original_settings': original}
    start_ns = time.time_ns()
    sized = False
    process = None
    try:
        fml = root / 'run/config/fml.toml'
        fml.write_bytes(fml.read_bytes().replace(b'earlyWindowControl = true', b'earlyWindowControl = false'))
        process = subprocess.Popen(command, cwd=root, env=env, start_new_session=True)
        while process.poll() is None:
            if not sized:
                clients = json.loads(subprocess.check_output(['hyprctl', '-j', 'clients'], text=True))
                matches = [c for c in clients if c['title'] == 'Runic Gods Showcase Capture']
                if len(matches) == 1:
                    address = 'address:' + matches[0]['address']
                    # Hyprland 0.55+ uses Lua dispatchers. Target only this fixture's window.
                    for dispatch in [
                            f'hl.dsp.window.float({{action="set", window="{address}"}})',
                            f'hl.dsp.window.resize({{x=1920, y=1080, relative=false, window="{address}"}})',
                            f'hl.dsp.window.move({{workspace="5", follow=false, window="{address}"}})']:
                        result = subprocess.run(['hyprctl', 'dispatch', dispatch], capture_output=True, text=True)
                        if result.returncode:
                            raise RuntimeError('Window setup failed: ' + result.stdout + result.stderr)
                    sized = True
                    record['window_address'] = address
                    print('Showcase window set to 1920x1080 on workspace 5.', flush=True)
            time.sleep(1)
        record['exit_code'] = process.returncode
    except BaseException as error:
        record['runner_error'] = str(error)
        # Never restore options or move a save while the game can still write them.
        if process is not None and process.poll() is None:
            os.killpg(process.pid, signal.SIGTERM)
            try:
                process.wait(timeout=20)
            except subprocess.TimeoutExpired:
                os.killpg(process.pid, signal.SIGKILL)
                process.wait(timeout=10)
        record['exit_code'] = 1
    finally:
        for rel, before in original.items():
            destination = root / 'run' / rel
            if before is not None:
                shutil.copy2(run / 'backup' / rel, destination)
            elif destination.exists():
                destination.unlink()
        record['settings_restored'] = all(
            digest(root / 'run' / rel) == before if before is not None else not (root / 'run' / rel).exists()
            for rel, before in original.items())
        if save.exists():
            archive = output / 'worlds' / world
            archive.parent.mkdir(exist_ok=True)
            shutil.move(str(save), str(archive))
            record['archived_world'] = str(archive.relative_to(root))
        record['existing_worlds_unchanged'] = all(
            (root / 'run/saves' / name / 'level.dat').is_file()
            and digest(root / 'run/saves' / name / 'level.dat') == before for name, before in worlds_before.items())
        for picture in (root / 'run/screenshots').glob('showcase_*.png'):
            if picture.stat().st_mtime_ns >= start_ns:
                shutil.copy2(picture, run / 'screenshots' / picture.name)
        for name in ('latest.log', 'debug.log'):
            path = root / 'run/logs' / name
            if path.exists() and path.stat().st_mtime_ns >= start_ns:
                shutil.copy2(path, run / 'logs' / name)
        latest = (run / 'logs/latest.log').read_text(errors='replace') if (run / 'logs/latest.log').exists() else ''
        record['fixture_complete'] = 'SHOWCASE: complete' in latest
        record['fixture_failures'] = [line for line in latest.splitlines()
                                      if ('VA: step' in line and 'failed' in line) or 'SHOWCASE: server scene failed' in line]
        record['screenshots'] = sorted(p.name for p in (run / 'screenshots').glob('*.png'))
        (run / 'capture.json').write_text(json.dumps(record, indent=2) + '\n')
    print('Capture record:', run / 'capture.json', flush=True)
    if not record['settings_restored'] or not record['existing_worlds_unchanged']:
        raise SystemExit('Runtime restoration check failed; inspect capture.json')
    if record.get('runner_error'):
        raise SystemExit(record['runner_error'])
    if not record['fixture_complete'] or record['fixture_failures'] or not record['screenshots']:
        raise SystemExit('Showcase fixture incomplete; inspect capture.json and logs/latest.log')
    raise SystemExit(record.get('exit_code', 1))


if __name__ == '__main__':
    main()
