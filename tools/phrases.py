"""Regenerate docs/phrases.md using only the public catalog."""
import json
from zhuzhik import ROOT, catalog

catalog()
out = ['# Все 107 вариантов Жужика', '',
       '[К проекту](../README.md) · [Машиночитаемый каталог](../catalog/rotation.json) · [Карта 616 файлов](../catalog/events.csv)', '',
       'Номер в заголовке — имя файла в роботе. В таблице указан номер записи для сборки. Жирным отмечен первый вариант для JZ63. Чтобы изменить текст, отредактируйте JSON и выполните `python3 tools/phrases.py`. Аудио обновляется отдельно.', '',
       'Двенадцать дополнительных файлов старта получают тот же звук, что и `7.ogg`. Файл `45.ogg` слышен и при ручном поиске. Названия комнат описывают предполагаемые штатные ответы. Прошивка может выбрать общий ответ.', '']
for group in json.loads((ROOT/'catalog/rotation.json').read_text(encoding='utf-8')):
    out += [f"## {group['event']} · `{group['slot']}.ogg`", '',
            '| № | Запись | Реплика |', '|---|---|---|']
    for row in group['lines']:
        label = row['label']
        if row['id'] == group['first']:
            label = '**'+label+'**'
        msg = row['text'].replace('|','&#124;').replace('\n',' ')
        out.append(f"| {label} | `{row['id']}.ogg` | {msg} |")
    out.append('')
(ROOT/'docs/phrases.md').write_text('\n'.join(out),encoding='utf-8')
