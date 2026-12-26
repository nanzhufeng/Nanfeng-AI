import { copyFile, mkdir, readFile } from 'node:fs/promises';
import { execFileSync } from 'node:child_process';
import { resolve } from 'node:path';

const root = resolve(import.meta.dirname, '..');
const destination = process.env.NANFENG_RELEASE_DIR;
if (!destination) throw new Error('必须通过 NANFENG_RELEASE_DIR 指定 GitHub 发布文件夹。');
const baselineCatalog = process.env.NANFENG_RELEASE_BASELINE_CATALOG;
if (!baselineCatalog) throw new Error('必须通过 NANFENG_RELEASE_BASELINE_CATALOG 指定上一验收版本冻结的模型目录。');
const affectedPresets = (process.env.NANFENG_MODEL_UPGRADE_PRESETS ?? '').split(',').map(preset => preset.trim()).filter(Boolean);

const gradle = await readFile(resolve(root, 'app/build.gradle.kts'), 'utf8');
const androidVersion = gradle.match(/versionName\s*=\s*"(\d+\.\d+\.\d+)"/u)?.[1];
const desktopConfig = JSON.parse(await readFile(resolve(root, 'desktop/src-tauri/tauri.conf.json'), 'utf8'));
const desktopVersion = desktopConfig.version;
if (!androidVersion || androidVersion !== desktopVersion) throw new Error('Android 与 macOS 必须使用相同的简洁正式版本号。');

const assets = [
  ['android', resolve(root, 'app/build/outputs/apk/release/南枫AI.apk'), `Nanfeng-AI-Android-${androidVersion}.apk`, process.env.NANFENG_ANDROID_MODEL_UPGRADE_RECEIPT],
  ['macos', resolve(root, `desktop/src-tauri/target/release/bundle/dmg/Nanfeng-AI-macOS-${desktopVersion}.dmg`), `Nanfeng-AI-macOS-${desktopVersion}.dmg`, process.env.NANFENG_MACOS_MODEL_UPGRADE_RECEIPT],
];
for (const [platform, candidate, , receipt] of assets) {
  execFileSync('python3', [
    resolve(root, 'scripts/verify_model_upgrade_acceptance.py'), '--platform', platform, '--candidate', candidate,
    '--baseline-catalog', baselineCatalog,
    ...affectedPresets.flatMap(preset => ['--preset', preset]),
    ...(receipt ? ['--receipt', receipt] : []),
  ], { stdio: 'inherit' });
}
await mkdir(destination, { recursive: true });
for (const [, source, name] of assets) await copyFile(source, resolve(destination, name));
console.log(JSON.stringify({ version: androidVersion, destination, assets: assets.map(([, , name]) => name) }));
