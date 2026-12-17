"""Verify the approved resources and optional APK without an Android runtime."""
from pathlib import Path
import hashlib
import sys
import zipfile

base = Path(__file__).resolve().parent
main = base.parent / 'app/src/main'
languages = [line.split('|')[0].split('-')[0] for line in
             (main/'assets/labels.txt').read_text(encoding='utf-8').splitlines()]
assert len(set(languages)) == 10 and languages[0] == 'en'
expected = {f'{kind}_{lang}.mp4' for lang in languages for kind in ('purpose', 'guide')}
digests = {name: digest for digest, name in
           (line.split() for line in (base/'SHA256SUMS').read_text().splitlines())}
assert expected == set(digests) == {p.name for p in (main/'res/raw').glob('*.mp4')}
for name in expected:
    source = main/'res/raw'/name
    assert hashlib.sha256(source.read_bytes()).hexdigest() == digests[name], name
    cues = (base/'subtitles'/source.with_suffix('.srt').name).read_text(encoding='utf-8')
    assert cues.count(' --> ') == (7 if name.startswith('guide') else 8), name
if len(sys.argv) > 1:
    with zipfile.ZipFile(sys.argv[1]) as apk:
        assert sorted(f for f in apk.namelist() if f.endswith('.mp4')) == sorted('res/raw/'+n for n in expected)
        for name in expected:
            item = apk.getinfo('res/raw/'+name)
            assert item.compress_type == zipfile.ZIP_STORED
            assert hashlib.sha256(apk.read(item)).hexdigest() == digests[name]
print('Verified all 20 approved videos and matching subtitle files.')
