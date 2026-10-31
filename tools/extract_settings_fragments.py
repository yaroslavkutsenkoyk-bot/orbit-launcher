# Builds app/src/main/assets/settings_fragments.tsv from an AOSP packages/apps/Settings checkout:
#   python3 tools/extract_settings_fragments.py path/to/Settings > app/src/main/assets/settings_fragments.tsv
import os, re, sys, collections
root = sys.argv[1]
pairs = {}
amb = 0
for d, _, fs in os.walk(os.path.join(root, 'src')):
    for f in fs:
        if not (f.endswith('.java') or f.endswith('.kt')): continue
        s = open(os.path.join(d, f), encoding='utf-8', errors='ignore').read()
        pkg = re.search(r'^\s*package\s+([\w.]+)', s, re.M)
        if not pkg: continue
        cls = f.rsplit('.', 1)[0]
        xmls = []
        for m in re.finditer(r'getPreferenceScreenResId\s*\(\s*\)[^{=]*(?:\{[^}]*?|=\s*)R\.xml\.(\w+)', s, re.S):
            xmls.append(m.group(1))
        for m in re.finditer(r'addPreferencesFromResource\s*\(\s*R\.xml\.(\w+)', s):
            xmls.append(m.group(1))
        for m in re.finditer(r'setPreferencesFromResource\s*\(\s*R\.xml\.(\w+)', s):
            xmls.append(m.group(1))
        # "isMonkeyRunning() ? R.xml.placeholder : R.xml.real" — take every xml in the method body
        for m in re.finditer(r'getPreferenceScreenResId\s*\(\s*\)[^{=]*(?:\{(.*?)\n\s{4}\}|=([^\n]*))', s, re.S):
            xmls += re.findall(r'R\.xml\.(\w+)', (m.group(1) or '') + (m.group(2) or ''))
        for m in re.finditer(r'(?:BaseSearchIndexProvider|SearchIndexProvider)\s*\(\s*R\.xml\.(\w+)', s):
            xmls.append(m.group(1))
        xmls = [x for x in dict.fromkeys(xmls) if not x.startswith('placeholder')]
        if len(xmls) == 1:
            pairs[pkg.group(1) + '.' + cls] = xmls[0]
        elif len(xmls) > 1:
            amb += 1
            pairs[pkg.group(1) + '.' + cls] = xmls[0]
print(len(pairs), 'fragments mapped,', amb, 'with several xml refs', file=sys.stderr)
for k in sorted(pairs): print(k + '\t' + pairs[k])
