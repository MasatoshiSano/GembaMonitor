#!/usr/bin/env python3
"""Assisted ADB UI automation for v0.5.2 on one Pixel 10a (stdlib only).
Run from the user's normal Mac terminal. Never install/uninstall/clear data,
edit registrations, calibration or mail settings, or send an actual email.
Only the script's own temporary UI dump is removed; rotation is restored.
"""
import os
import re
import struct
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET
from datetime import datetime
from pathlib import Path

ROOT = Path(__file__).resolve().parent
PKG = 'jp.skydive.signaltower'
SDK = Path(os.environ.get('ANDROID_HOME') or os.environ.get('ANDROID_SDK_ROOT') or '/opt/homebrew/share/android-commandlinetools')
ADB = SDK / 'platform-tools' / 'adb'

class CheckError(RuntimeError):
    pass

class SkipMonitor(CheckError):
    pass


def require(condition, message):
    if not condition:
        raise CheckError(message)


def run(args, timeout=25, binary=False):
    result = subprocess.run(args, capture_output=True, timeout=timeout)
    if result.returncode != 0:
        # Do not print ADB serial numbers, addresses, app settings or raw output.
        raise CheckError(f'Command failed ({result.returncode}): {Path(str(args[0])).name}')
    return result.stdout if binary else result.stdout.decode('utf-8', errors='replace').strip()


def png_size(data):
    require(len(data) >= 24 and data[:8] == b'\x89PNG\r\n\x1a\n' and data[12:16] == b'IHDR', 'Invalid screenshot PNG')
    return struct.unpack('>II', data[16:24])


def bounds(node):
    match = re.fullmatch(r'\[(\d+),(\d+)\]\[(\d+),(\d+)\]', node.get('bounds', ''))
    return tuple(map(int, match.groups())) if match else None


def visible_nodes(tree):
    return [n for n in tree.iter('node') if n.get('package') == PKG and n.get('enabled') == 'true' and n.get('visible-to-user', 'true') == 'true' and bounds(n)]


def matching(tree, label, *, contains=False):
    def match(value):
        return label in value if contains else label == value
    return [n for n in visible_nodes(tree) if match(n.get('text', '')) or match(n.get('content-desc', ''))]


def tappable(tree, label, allow_list_item=False):
    matched = matching(tree, label)
    click = [n for n in matched if n.get('clickable') == 'true']
    if len(click) == 1:
        return click[0]
    if allow_list_item and not click and len(matched) == 1:
        # Only use this fallback on a specifically opened spinner menu.
        return matched[0]
    raise CheckError(f'Expected exactly one tappable app control: {label}')


def summary(tree):
    for n in visible_nodes(tree):
        m = re.search(r'(\d+)台登録\s*•\s*(\d+)台準備完了\s*•\s*(\d+)人数エリア', n.get('text', ''))
        if m:
            return tuple(map(int, m.groups()))
    return None


class PixelTest:
    def __init__(self):
        require(ADB.is_file(), 'ADB not found in existing Android SDK')
        devices = run([str(ADB), 'devices'])
        serials = [line.split()[0] for line in devices.splitlines() if len(line.split()) == 2 and line.split()[1] == 'device']
        require(len(serials) == 1, 'Connect exactly one authorized Android device')
        self.serial = serials[0]
        require(self.adb('shell', 'getprop', 'ro.product.model') == 'Pixel 10a', 'Connected device is not Pixel 10a')
        info = self.adb('shell', 'dumpsys', 'package', PKG)
        require(re.search(r'\bversionName=0\.5\.2\b', info) is not None, 'Expected v0.5.2 is not installed')
        self.old_accel = self.adb('shell', 'settings', 'get', 'system', 'accelerometer_rotation')
        self.old_rotation = self.adb('shell', 'settings', 'get', 'system', 'user_rotation')
        require(self.old_accel in ('0','1') and self.old_rotation in ('0','1','2','3'), 'Cannot safely restore original rotation settings; stopped')
        os.umask(0o077)
        self.out = ROOT / 'local-private' / ('pixel-auto-v052-' + datetime.now().strftime('%Y%m%d-%H%M%S') + '-' + uuid.uuid4().hex[:6])
        self.out.mkdir(parents=True)
        self.report = self.out / 'results.txt'
        self.temp = '/data/local/tmp/gemba-ui-' + uuid.uuid4().hex + '.xml'
        self.test_monitor = False
        self.modified_rotation = False
        self.baseline = None
        self.results = []
        self.log('PASS', 'Authorized Pixel 10a, installed version 0.5.2')

    def adb(self, *args, binary=False, timeout=25):
        return run([str(ADB), '-s', self.serial, *args], timeout=timeout, binary=binary)

    def log(self, state, msg):
        line = f'{state}: {msg}'
        self.results.append((state, msg))
        print(line, flush=True)
        with self.report.open('a', encoding='utf-8') as f:
            f.write(line + '\n')

    def focus(self):
        lines = self.adb('shell', 'dumpsys', 'window').splitlines()
        current = next((line for line in lines if 'mCurrentFocus=' in line), '')
        focused_app = next((line for line in lines if 'mFocusedApp=' in line), '')
        return PKG in current or ('PopupWindow' in current and PKG in focused_app)

    def ui(self):
        require(self.focus(), 'GembaMonitor is not the focused app; unlock the phone and reopen the app')
        raw = None
        for attempt in range(3):
            try:
                self.adb('shell', 'uiautomator', 'dump', self.temp, timeout=20)
                raw = self.adb('exec-out', 'cat', self.temp, binary=True)
                tree = ET.fromstring(raw)
                require(bool(visible_nodes(tree)), 'No accessible GembaMonitor nodes')
                require(self.focus(), 'App focus changed during UI read')
                return tree, raw
            except (ET.ParseError, subprocess.TimeoutExpired, CheckError):
                time.sleep(.7)
        raise CheckError('Could not obtain stable target-app UI hierarchy')

    def screen(self):
        require(self.focus(), 'App focus changed; screenshot cancelled')
        data = self.adb('exec-out', 'screencap', '-p', binary=True)
        size = png_size(data)
        require(self.focus(), 'App focus changed during screenshot; not saving')
        return data, size

    def wait_for(self, label, *, contains=False, timeout=12):
        deadline = time.monotonic() + timeout
        while True:
            tree, _ = self.ui()
            if matching(tree, label, contains=contains):
                return tree
            if time.monotonic() >= deadline:
                raise CheckError(f'App UI did not display: {label}')
            time.sleep(.5)

    def tap(self, label, *, allow_list_item=False):
        tree, _ = self.ui()
        node = tappable(tree, label, allow_list_item=allow_list_item)
        x1,y1,x2,y2 = bounds(node)
        _,(w,h) = self.screen()
        require(0 <= x1 < x2 <= w and 0 <= y1 < y2 <= h, f'Control clipped or outside screen: {label}')
        require(self.focus(), 'App focus changed before tap; cancelled')
        self.adb('shell', 'input', 'tap', str((x1+x2)//2), str((y1+y2)//2))
        time.sleep(.5)

    def capture(self, name, orientation, controls=()):
        tree, raw = self.ui()
        data,(w,h) = self.screen()
        self.out.joinpath(name+'.png').write_bytes(data)
        self.out.joinpath(name+'.xml').write_bytes(raw)
        actual = 'portrait' if h>w else 'landscape' if w>h else 'unknown'
        require(actual == orientation, f'{name}: expected {orientation}, got {actual} ({w}x{h})')
        for label in controls:
            n = tappable(tree, label)
            x1,y1,x2,y2 = bounds(n)
            require(0 <= x1 < x2 <= w and 0 <= y1 < y2 <= h, f'{name}: inaccessible or clipped control {label}')
        self.log('PASS', f'{name}: {w}x{h}, {len(controls)} expected controls within screen')
        return tree

    def rotate(self, value):
        require(self.focus(), 'App focus changed; no rotation performed')
        self.modified_rotation = True
        self.adb('shell','settings','put','system','accelerometer_rotation','0')
        self.adb('shell','settings','put','system','user_rotation',str(value))
        expected = 'portrait' if value in (0,2) else 'landscape'
        for _ in range(18):
            time.sleep(.55)
            _,(w,h) = self.screen()
            if (h>w if expected=='portrait' else w>h):
                time.sleep(1.0)
                return
        raise CheckError(f'Display did not rotate to {expected}')

    def go_home(self):
        self.tap('監視')
        self.wait_for('設備・人数の状態')

    def history_open(self):
        self.tap('履歴')
        self.wait_for('設備・人数の履歴')
        self.wait_for('履歴の表示期間')

    def history_period(self, label):
        self.tap('履歴の表示期間')
        self.wait_for(label)
        self.tap(label, allow_list_item=True)
        self.assert_period(label)
        self.tap('更新')
        self.wait_for('設備・人数の履歴')
        self.log('PASS', f'History range {label} selected, update pressed')

    def assert_period(self, label):
        tree = self.wait_for('履歴の表示期間')
        # The closed spinner itself, or one of its descendants, must expose the selected label.
        spinners = matching(tree,'履歴の表示期間')
        require(any(any(n.get('text') == label or n.get('content-desc') == label for n in spinner.iter('node')) for spinner in spinners), f'History selected range could not be confirmed: {label}')

    def history_close(self):
        self.tap('閉じる')
        self.wait_for('設備・人数の状態')

    def check_mail_off(self):
        self.tap('通知')
        tree = self.wait_for('通知設定')
        # Fail closed unless the explicit OFF status is present; never toggle any setting.
        safe = bool(matching(tree,'自動送信 OFF',contains=True)) and not matching(tree,'自動送信 ON',contains=True)
        self.go_home()
        return safe

    def start_monitor(self, orientation):
        if not self.check_mail_off():
            raise SkipMonitor('Auto email OFF could not be confirmed; monitoring not started')
        tree,_ = self.ui()
        if not matching(tree,'監視を開始'):
            raise SkipMonitor('No enabled monitoring start control; no configuration edited')
        self.test_monitor = True  # Set before tapping, so cleanup runs even if a later UI read fails.
        self.tap('監視を開始')
        deadline = time.monotonic() + 10
        while True:
            tree,_ = self.ui()
            if matching(tree,'確認して開始') or matching(tree,'● 監視中',contains=True):
                break
            require(time.monotonic() < deadline, 'Monitoring neither started nor showed the expected confirmation')
            time.sleep(.5)
        if matching(tree,'確認して開始'):
            # This confirmation is part of the app safety design; never bypass it silently.
            self.capture('confirm-'+orientation, orientation, ('確認して開始','取消'))
            print('\n端末のカメラ映像で、設備・人数エリアの枠が実物に一致していますか？', flush=True)
            try:
                answer = input('一致し、安全な試験環境なら y、違う/不明なら Enter（監視をスキップ）: ').strip().lower()
            except EOFError:
                answer = ''
            if answer != 'y':
                self.tap('取消')
                self.test_monitor = False
                raise SkipMonitor('Physical camera alignment was not confirmed; monitoring skipped')
            self.tap('確認して開始')
        try:
            self.wait_for('● 監視中',contains=True)
            self.wait_for('監視を停止')
        except CheckError:
            self.log('FAIL','Monitoring start did not reach active state; no settings changed')
            raise
        self.capture('monitor-active-'+orientation, orientation, ('監視を停止','履歴'))
        self.log('PASS',f'{orientation} monitoring start confirmed by actual UI status; detection accuracy not established')

    def stop_monitor(self, orientation):
        self.tap('監視を停止')
        self.wait_for('○ 監視停止')
        self.test_monitor = False
        self.capture('monitor-stopped-'+orientation, orientation, ('監視を開始','履歴'))
        self.log('PASS', f'{orientation} monitor stop confirmed')

    def test(self):
        # Bring the authorized target app forward; do not force-stop or clear it.
        self.adb('shell','am','start','-n',PKG+'/.MainActivity')
        time.sleep(1.4)
        self.wait_for('監視')
        initial,_ = self.ui()
        require(not matching(initial,'● 監視中',contains=True) and not matching(initial,'監視を停止'), 'App already monitoring; stop operational monitoring yourself before testing')
        self.go_home()
        self.rotate(1)
        tree = self.capture('01-landscape-monitor', 'landscape', ('監視','設備','人数','履歴','通知'))
        self.baseline = summary(tree)
        if self.baseline is not None:
            self.log('PASS', f'Existing UI baseline: {self.baseline[0]} equipment, {self.baseline[1]} calibrated-ready, {self.baseline[2]} people areas')
        else:
            self.log('UNVERIFIED','Existing registration counts were not readable on the monitor screen')
        self.history_open()
        self.history_period('直近250件')
        self.capture('02-landscape-history', 'landscape', ('履歴の表示期間','更新','閉じる'))
        self.rotate(0)
        self.wait_for('設備・人数の履歴')
        self.assert_period('直近250件')
        self.capture('03-portrait-history-after-rotation','portrait',('履歴の表示期間','更新','閉じる'))
        self.history_period('1時間')
        self.capture('04-portrait-history-range','portrait',('履歴の表示期間','更新','閉じる'))
        self.history_close()
        self.capture('05-portrait-monitor','portrait',('監視','設備','人数','履歴','通知'))
        self.history_open()
        self.history_period('15分')
        self.capture('06-portrait-history-open','portrait',('履歴の表示期間','更新','閉じる'))
        self.rotate(1)
        self.wait_for('設備・人数の履歴')
        self.assert_period('15分')
        self.capture('07-landscape-history-after-rotation','landscape',('履歴の表示期間','更新','閉じる'))
        self.history_close()
        self.log('PASS','History opened, period changed, refreshed, rotated both ways and closed')
        # Monitoring is optional if safety conditions cannot be confirmed; UI tests remain valid.
        try:
            print('\n監視試験では新しい履歴が追加される場合があります。既存の履歴は削除しません。', flush=True)
            try:
                answer = input('安全な試験環境で監視を開始してよければ y、見送るなら Enter: ').strip().lower()
            except EOFError:
                answer = ''
            if answer != 'y':
                raise SkipMonitor('Monitoring trial not confirmed; history and rotation checks completed')
            self.start_monitor('landscape')
            self.stop_monitor('landscape')
            self.start_monitor('landscape')
            self.rotate(0)
            self.wait_for('○ 監視停止')
            self.wait_for('監視を開始')
            self.test_monitor = False
            self.capture('08-portrait-rotation-stops-monitor','portrait',('監視を開始','履歴'))
            self.log('PASS','Active monitoring stopped on landscape-to-portrait rotation')
            self.start_monitor('portrait')
            self.stop_monitor('portrait')
        except SkipMonitor as exc:
            self.log('SKIP',str(exc))
        # Registration counts should not change; new test history rows are expected if monitoring ran.
        self.rotate(1)
        tree = self.capture('09-landscape-monitor-final','landscape',('監視','設備','人数','履歴','通知'))
        after = summary(tree)
        if self.baseline is not None and after is not None:
            require(after == self.baseline,'Registration or calibrated-ready counts changed during test')
            self.log('PASS','Equipment, calibrated-ready, and people-area counts unchanged during test')
        else:
            self.log('UNVERIFIED','Full registration content preservation could not be checked by UI count')
        self.history_open()
        self.history_period('直近250件')
        self.capture('10-landscape-history-final','landscape',('履歴の表示期間','更新','閉じる'))
        self.history_close()
        self.log('UNVERIFIED','Actual historical row preservation and text rendering need screenshot review; camera detection accuracy requires a controlled physical scene')

    def cleanup(self):
        if self.test_monitor:
            try:
                tree,_ = self.ui()
                if matching(tree,'確認して開始') and matching(tree,'取消'):
                    self.tap('取消')
                    self.log('PASS','Unconfirmed test monitoring cancelled in cleanup')
                elif matching(tree,'監視を停止'):
                    self.tap('監視を停止')
                    self.wait_for('○ 監視停止')
                    self.log('PASS','Test monitoring stopped in cleanup')
                elif matching(tree,'○ 監視停止'):
                    self.log('PASS','Test monitor already stopped')
                else:
                    self.log('UNVERIFIED','Could not verify test monitoring is stopped; check app before leaving')
            except Exception:
                self.log('FAIL','Could not stop test monitoring automatically; check app immediately')
        if self.modified_rotation:
            try:
                self.adb('shell','settings','put','system','user_rotation',self.old_rotation)
                self.adb('shell','settings','put','system','accelerometer_rotation',self.old_accel)
                require(self.adb('shell','settings','get','system','user_rotation')==self.old_rotation and self.adb('shell','settings','get','system','accelerometer_rotation')==self.old_accel,'Rotation setting restoration not confirmed')
                self.log('PASS','Original rotation settings restored')
            except Exception:
                self.log('FAIL','Original rotation settings restoration could not be confirmed; check Android rotation setting')
        try:
            self.adb('shell','rm','-f',self.temp)
        except Exception:
            self.log('UNVERIFIED','Temporary test UI dump cleanup not confirmed')
        print(f'Private evidence: {self.out.relative_to(ROOT)}',flush=True)
        print(f'PASS {sum(s=="PASS" for s,_ in self.results)} / FAIL {sum(s=="FAIL" for s,_ in self.results)} / SKIP or UNVERIFIED {sum(s in ("SKIP","UNVERIFIED") for s,_ in self.results)}',flush=True)


def main():
    tester = None
    try:
        tester = PixelTest()
        tester.test()
    except (CheckError, subprocess.TimeoutExpired, KeyboardInterrupt) as exc:
        msg = str(exc) or 'Interrupted by user'
        if tester:
            tester.log('FAIL',msg)
        else:
            print('STOP:',msg, file=sys.stderr)
        return 1
    finally:
        if tester:
            tester.cleanup()
    return 1 if any(s=='FAIL' for s,_ in tester.results) else 0

if __name__ == '__main__':
    sys.exit(main())
