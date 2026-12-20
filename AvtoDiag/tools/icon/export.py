import sys, json, os
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
ROOT = os.path.dirname(os.path.dirname(HERE))
from geom import variant, to_path
parts = [p.simplify(0.02, preserve_topology=True) for p in variant('D2')]
paths = [to_path(p, 2) for p in parts]
json.dump({'final': paths}, open(os.path.join(HERE, 'final.json'), 'w'))
xml = '''<?xml version="1.0" encoding="utf-8"?>
<!-- Ilova belgisi: oq mashina va kalitli doira (ko'k fon — @color/ic_launcher_background).
     Ichida bo'shliqlar haqiqiy teshik, shuning uchun monoxrom (mavzuli) belgi sifatida ham ishlatiladi.
     Asosiy shakllar 66dp xavfsiz doira ichida. -->
<!-- Yo'llar uzun: belgi bir marta rasterlanadi, tezlikka ta'sir qilmaydi (VectorPath). -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools"
    tools:ignore="VectorPath"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
'''
for name, d in zip(['car', 'badge'], paths):
    xml += f'''    <path
        android:name="{name}"
        android:fillColor="#FFFFFF"
        android:fillType="evenOdd"
        android:pathData="{d}" />
'''
xml += '</vector>\n'
open(os.path.join(ROOT, 'app/src/main/res/drawable/ic_launcher_foreground.xml'), 'w').write(xml)
print(len(xml), 'bytes', [len(p) for p in paths])
