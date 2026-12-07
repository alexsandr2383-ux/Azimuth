from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Cm, Pt, RGBColor

DARK = RGBColor(0x1F, 0x3D, 0x33)
ACCENT = RGBColor(0x2E, 0x6B, 0x52)
MUTED = RGBColor(0x5E, 0x6F, 0x66)
RED = RGBColor(0x9B, 0x2C, 0x2C)


def shade(cell, color):
    tcPr = cell._tc.get_or_add_tcPr()
    shd = OxmlElement('w:shd')
    shd.set(qn('w:fill'), color)
    tcPr.append(shd)


def cell_margins(table, top=40, bottom=40, left=70, right=70):
    tblPr = table._tbl.tblPr
    mar = OxmlElement('w:tblCellMar')
    for side, value in (('top', top), ('bottom', bottom), ('left', left), ('right', right)):
        node = OxmlElement(f'w:{side}')
        node.set(qn('w:w'), str(value))
        node.set(qn('w:type'), 'dxa')
        mar.append(node)
    tblPr.append(mar)


def no_split(row):
    trPr = row._tr.get_or_add_trPr()
    trPr.append(OxmlElement('w:cantSplit'))


def field(paragraph, code):
    run = paragraph.add_run()
    fld = OxmlElement('w:fldSimple')
    fld.set(qn('w:instr'), code)
    run._r.addnext(fld)


def add_page_numbers(section):
    p = section.footer.paragraphs[0]
    p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
    p.add_run('Азимут 0.10.0 · стр. ').font.size = Pt(8)
    p.runs[-1].font.color.rgb = MUTED
    field(p, 'PAGE')
    p.add_run(' из ').font.size = Pt(8)
    p.runs[-1].font.color.rgb = MUTED
    field(p, 'NUMPAGES')


def set_repeat_header(row):
    trPr = row._tr.get_or_add_trPr()
    tblHeader = OxmlElement('w:tblHeader')
    trPr.append(tblHeader)


def heading(doc, text, first=False):
    p = doc.add_paragraph()
    p.paragraph_format.space_before = Pt(0 if first else 12)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.keep_with_next = True
    run = p.add_run(text)
    run.bold = True
    run.font.size = Pt(12.5)
    run.font.color.rgb = ACCENT
    border = OxmlElement('w:pBdr')
    bottom = OxmlElement('w:bottom')
    bottom.set(qn('w:val'), 'single')
    bottom.set(qn('w:sz'), '8')
    bottom.set(qn('w:space'), '2')
    bottom.set(qn('w:color'), 'B7C7BE')
    border.append(bottom)
    p._p.get_or_add_pPr().append(border)


def note(doc, text, color=MUTED):
    p = doc.add_paragraph()
    p.paragraph_format.space_after = Pt(4)
    r = p.add_run(text)
    r.font.size = Pt(8.5)
    r.font.color.rgb = color


def checklist(doc, rows):
    widths = [Cm(0.8), Cm(4.2), Cm(7.2), Cm(4.3), Cm(1.5)]
    table = doc.add_table(rows=1, cols=5)
    table.alignment = WD_TABLE_ALIGNMENT.CENTER
    table.style = 'Table Grid'
    cell_margins(table)
    hdr = table.rows[0]
    set_repeat_header(hdr)
    for i, (text, width) in enumerate(zip(['№', 'Проверка', 'Как проверить', 'Ожидаемый результат', 'OK?'], widths)):
        cell = hdr.cells[i]
        cell.width = width
        cell.text = ''
        p = cell.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
        r = p.add_run(text)
        r.bold = True
        r.font.size = Pt(8.5)
        r.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
        shade(cell, '1F3D33')
    for index, row in enumerate(rows, start=1):
        cells = table.add_row().cells
        no_split(table.rows[-1])
        for i, width in enumerate(widths):
            cells[i].width = width
            cells[i].text = ''
            p = cells[i].paragraphs[0]
            p.paragraph_format.space_after = Pt(0)
            p.paragraph_format.line_spacing = 1.0
            if i in (0, 4):
                p.alignment = WD_ALIGN_PARAGRAPH.CENTER
            if i == 0:
                text = str(index)
            elif i == 4:
                text = "☐"
            else:
                text = row[i - 1]
            r = p.add_run(text)
            r.font.size = Pt(8.5)
        if index % 2 == 0:
            for c in cells:
                shade(c, 'F2F7F4')
    doc.add_paragraph().paragraph_format.space_after = Pt(0)
    return table


def add_bullets(doc, items):
    for item in items:
        p = doc.add_paragraph(style='List Bullet')
        p.paragraph_format.space_after = Pt(2)
        r = p.add_run(item)
        r.font.size = Pt(9)


doc = Document()
doc.core_properties.title = 'Азимут 0.10.0 — полевой чек-лист'
doc.core_properties.subject = 'Что проверить на телефоне и ПК перед выездом'
doc.core_properties.author = 'Азимут'

section = doc.sections[0]
section.page_width = Cm(21)
section.page_height = Cm(29.7)
section.top_margin = Cm(1.4)
section.bottom_margin = Cm(1.3)
section.left_margin = Cm(1.5)
section.right_margin = Cm(1.5)

style = doc.styles['Normal']
style.font.name = 'Arial'
style.font.size = Pt(9.5)
style.paragraph_format.space_after = Pt(3)

# Header
header = section.header.paragraphs[0]
header.alignment = WD_ALIGN_PARAGRAPH.RIGHT
hr = header.add_run('АЗИМУТ · ПОЛЕВАЯ ПРОВЕРКА')
hr.font.size = Pt(7.5)
hr.font.color.rgb = MUTED
add_page_numbers(section)

# Title block
p = doc.add_paragraph()
p.paragraph_format.space_after = Pt(0)
r = p.add_run('ПОЛЕВОЙ ЧЕК-ЛИСТ')
r.bold = True
r.font.size = Pt(22)
r.font.color.rgb = DARK

p = doc.add_paragraph()
p.paragraph_format.space_after = Pt(2)
r = p.add_run('Азимут 0.10.0 · что проверить перед выездом')
r.font.size = Pt(12)
r.font.color.rgb = ACCENT

p = doc.add_paragraph()
p.paragraph_format.space_after = Pt(8)
r = p.add_run(
    'Для release-сборки 0.10.0 (versionCode 29). Проверяй на телефоне с GPS и, где указано, '
    'на ПК с Windows. Заполняй квадраты: «✓» — работает, «✗» — проблема, «—» — неприменимо. '
    'Проблемы записывай в конце, с моделью телефона и версией Android.'
)
r.font.size = Pt(9)
r.font.color.rgb = MUTED

# Info table
info = doc.add_table(rows=2, cols=4)
info.style = 'Table Grid'
info.alignment = WD_TABLE_ALIGNMENT.CENTER
cell_margins(info, top=50, bottom=50)
labels = [('Сборка', '0.10.0 / 29'), ('Дата проверки', '____.__.2026'), ('Телефон / Android', '________________'), ('Проверял', '________________')]
for i, (label, value) in enumerate(labels):
    c = info.rows[0].cells[i]
    c.text = ''
    r = c.paragraphs[0].add_run(label.upper())
    r.bold = True
    r.font.size = Pt(7)
    r.font.color.rgb = MUTED
    shade(c, 'F2F7F4')
    c = info.rows[1].cells[i]
    c.text = ''
    r = c.paragraphs[0].add_run(value)
    r.font.size = Pt(9)

doc.add_paragraph().paragraph_format.space_after = Pt(0)

# 1
heading(doc, '1. Установка, данные и разрешения', first=True)
note(doc, 'Проверять после установки APK поверх прошлой версии. Данные должны остаться на месте.')
checklist(doc, [
    ('Версия и подпись', 'Настройки → О приложении: 0.10.0; установка поверх 0.9.3 без удаления данных.',
     'Версия 0.10.0, точки/треки/настройки на месте, приложение не просит «удалить старую версию».'),
    ('Разрешения', 'Первый запуск: геолокация, уведомления, микрофон (при записи голоса), камера/фото.',
     'Разрешения выданы; отказ не роняет приложение, функция объясняет причину.'),
    ('Резервная копия', 'Данные → «Создать резервную копию»; дождаться завершения.',
     'Файл .zip создан, ошибок нет; в папке нет зависших .tmp.'),
    ('Хранилище', 'Проверить свободное место (≥2 ГБ) и путь NavData.',
     'Путь отображается, запись трека/фото не падает с «нет места».'),
])

# 2
heading(doc, '2. Карта и офлайн')
note(doc, 'Самый важный блок: в поле не будет интернета. Скачай область заранее.')
checklist(doc, [
    ('Офлайн-карта', 'Скачать «Карту этой области» дома; включить авиарежим; перезапустить приложение.',
     'Тайлы видны, карта двигается и масштабируется без сети.'),
    ('Слои и спутник', 'Меню → Слои: базовый слой, спутник/наложение, прозрачность.',
     'Слой переключается, наложение не перекрывает точки, «Без наложения» возвращает карту.'),
    ('Точки POI', 'Зум 8 / 12 / 13 / 16; включить и выключить «Точки POI».',
     'До z8 точек нет; z8–12 мелкие, с z12 полные, подписи с z13; синих кругов-кластеров нет.'),
    ('Вершины', 'Для разработчиков → «Показывать вершины»; ползунок порога 11.4–13; зум вокруг.',
     'Треугольники и высота; у безымянных только «2854 м», без слова «Вершина»; ниже порога скрыты.'),
    ('Моя позиция', 'Выйти на улицу, нажать кнопку «где я»; повернуть телефон.',
     'Синяя стрелка/точка на своей позиции, компас реагирует, камера не прыгает.'),
    ('Произвольная точка', 'Долгое нажатие на любое место карты → «Добавить точку/POI».',
     'Открывается «Новая точка» с координатами этого места; GPS-фикс не обязателен.'),
])

# 3
heading(doc, '3. GPS и запись трека')
checklist(doc, [
    ('Холодный старт GPS', 'На улице, ясное небо; открыть карту и ждать первый фикс.',
     'Фикс за 60 с (обычно быстрее), точность в разумных пределах, высота не «0».'),
    ('Запись', 'REC → имя/параметры → старт; 10 минут с выключенным экраном.',
     'Трек пишется в фоне, уведомление службы видно, линия не рвётся.'),
    ('Автосохранение', 'Настройки → Автосохранение «каждые 5 точек»; записать 10–15 точек.',
     'Точки появляются, после остановки трек сохранён в журнале.'),
    ('Стоп и GPX', 'Остановить запись → сохранить; Журнал → трек → экспорт GPX.',
     'Дистанция/время корректны, GPX открывается, время точек на месте (не «нет в GPX»).'),
    ('Блокировка/сворачивание', 'Во время записи свернуть приложение, заблокировать экран на 5 минут.',
     'Запись продолжается; после возврата интерфейс показывает актуальные данные.'),
    ('Энергия', '30–60 минут записи с экраном выключенным.',
     'Расход батареи предсказуемый, телефон не перегревается, ANR/крэшей нет.'),
])

doc.add_page_break()

# 4
heading(doc, '4. Точки, фото и голос', first=True)
checklist(doc, [
    ('Новая точка', 'Долгое нажатие на карте → «Добавить точку/POI»; заполнить название и описание.',
     'Точка сохраняется в выбранном месте, видна на карте и в журнале.'),
    ('Диктовка названия', 'В «Новой точке» нажать микрофон у поля «Название», сказать фразу.',
     'Открывается распознавание речи; текст появляется в поле, можно дополнить ещё раз.'),
    ('Диктовка описания', 'То же у поля «Описание»; проверить без GPS-фикса (в помещении).',
     'Текст распознаётся и дописывается; GPS не требуется.'),
    ('Голосовая заметка', 'В редакторе точки → «Голосовая заметка» → сказать → «Стоп» → сохранить.',
     'Заметка прикреплена, кнопка «Заметка 1» проигрывает звук; после перезапуска играет.'),
    ('Фото', '«Снять» и «Добавить фото»; сохранить точку.',
     'Фото прикреплены, открываются; удаление точки удаляет её фото и заметки.'),
    ('Голосовые команды', 'С гарнитурой/PTT: «покажи карту», «открой журнал», «построй маршрут домой», «запиши трек», «стоп».',
     'Команды выполняются; уход с карты отменяет микрофон, поздний ответ не срабатывает.'),
    ('Обучение фразе', '«Обучение голосовых команд» → своя фраза → действие → сохранить.',
     'Фраза появляется в списке, произнесение запускает действие.'),
])

# 5
heading(doc, '5. Маршрут и «Сусанин»')
checklist(doc, [
    ('Сегменты BRouter', 'Меню маршрута → «Скачать данные для роутинга»; дождаться.',
     'Сегменты скачаны, ошибок нет; маршрут строится без интернета.'),
    ('Маршрут', 'Откуда/Куда (моя позиция и точка на карте), транспорт «Эндуро», «Построить».',
     'Маршрут 2–10 км строится, время/дистанция соответствуют, линия на карте.'),
    ('Профили и via', 'Сменить транспорт, добавить промежуточную точку, включить «Без троп».',
     'Профиль применяется, via учитывается, предупреждения о запретах/бродах отображаются.'),
    ('«Сусанин»', 'Включить режим, построить коридор по треку; карточка коридора.',
     'Коридор — маршрут, кнопки «Очистить/Сохранить GPX/Вести по маршруту»; короткий перелёт даёт понятное сообщение.'),
    ('Флаги и старт', 'Старт/финиш на карте; «Вести по маршруту».',
     'Флаги старта/финиша различимы, ведение не сбрасывает маршрут при повороте экрана.'),
])

# 6
heading(doc, '6. Синхронизация и резервные копии')
checklist(doc, [
    ('SAF-папка', 'Настройки → Данные → Хранилище и синхронизация → «Папка / USB» → выбрать папку.',
     'Папка выбрана, путь виден, повторный выбор не создаёт «maps (1)».'),
    ('Малый синк', 'Создать точку/трек → «Синхронизировать сейчас».',
     'Статус ↑N ↓0 или ↑0 ↓N, конфликтов 0; файлы появились в папке.'),
    ('Большой файл', 'Опционально: файл 40 МБ в NavData → синк → удалить локально → синк.',
     'Файл уходит и возвращается целиком, без OOM; прогресс/ошибка понятны.'),
    ('WebDAV/LAN', 'Опционально: настроить второй транспорт и повторить малый синк.',
     'Синк работает, пароль/токен не попадает в settings.json.'),
    ('Конфликт', 'Изменить один файл с двух сторон → синк.',
     'Появляется конфликтная копия, исходные данные не теряются.'),
    ('Восстановление', '«Восстановить из копии» на тестовом наборе; проверить staging/rollback.',
     'Данные восстановлены, при ошибке старые данные целы, .tmp не остаётся.'),
])

doc.add_page_break()

# 7
heading(doc, '7. ИИ / Советник (бесплатные пресеты)', first=True)
note(doc, 'Ключи не входят в APK: нужен свой ключ Gemini, Groq, OpenRouter или GitHub Models. Без ключа — офлайн-шаблон.')
checklist(doc, [
    ('Выбор сервиса', 'Для разработчиков → «Настроить ИИ / Советник» → выбрать Gemini (или Groq).',
     'Сразу открывается диалог ключа, есть ссылка «Открыть сайт с ключом».'),
    ('Сохранение ключа', 'Получить ключ, вставить, «Сохранить»; перезапустить приложение.',
     'Ключ сохранён, облачный советник включён; ключ не виден в settings.json.'),
    ('Облачный ответ', 'Построить маршрут → «Советник»; ждать 5–20 с.',
     'Ответ по фактам маршрута, без выдуманных координат; при 401/429 — понятная причина.'),
    ('Переключение', 'Сменить Gemini → Groq, ввести второй ключ, вернуться на Gemini.',
     'Ключи не затираются, Base URL/модель меняются, офлайн-ответ остаётся доступен.'),
    ('Без сети', 'Авиарежим → «Советник».',
     'Показывается офлайн-бриф и сообщение «нет сети», приложение не зависает.'),
])

# 8
heading(doc, '8. Настройки и интерфейс')
checklist(doc, [
    ('Скорость входа', 'Открыть «Настройки» из меню 5 раз подряд.',
     'Открываются быстро и свёрнуто; тяжёлые блоки не грузятся, пока не открыты.'),
    ('Компактный вид', 'Переключить «Компактный вид» ↔ «Подробные настройки».',
     'Компактный скрывает «Ориентацию», «XYZ», «ООПТ»; подробный возвращает.'),
    ('Палитры', 'Интерфейс → Палитра: Шалфей / Графит / Песок.',
     'Цвета меняются, текст читается на солнце, иконки не разноцветные.'),
    ('Читаемость', 'Большая скорость, тёмная/светлая тема, скрытие системных кнопок.',
     'Крупные цифры, контраст, полноэкранный режим; вернуться можно жестом/кнопкой.'),
    ('Хранилище', 'Данные → «Хранилище и синхронизация».',
     'Открывается отдельный экран, бэкапы/конфликты не тормозят общие настройки.'),
])

# 9
heading(doc, '9. Стабильность и мелочи')
checklist(doc, [
    ('Долгий прогон', '1 час: карта + запись + точки + фото + синк.',
     'Нет крэшей/ANR, память не растёт бесконечно, телефон не кипятится.'),
    ('Мало места', 'Оставить <200 МБ, записать трек/сделать фото.',
     'Понятная ошибка, данные не портятся, приложение не падает.'),
    ('Перезапуск', 'Убить приложение из недавних, открыть снова.',
     'Настройки/точки/треки на месте, незавершённая запись корректно восстанавливается.'),
    ('Экспорт/импорт', 'GPX туда-обратно; импорт .mbtiles/.sqlitedb (если нужно).',
     'Файлы читаются, дубликаты не появляются, ошибки объясняются.'),
])

# 10
heading(doc, '10. Итог проверки')
p = doc.add_paragraph()
p.add_run('Найдено проблем: ').bold = True
p.add_run('____________________________________________________________')
p = doc.add_paragraph()
p.add_run('Что критично для выезда: ').bold = True
p.add_run('__________________________________________________________________')
p = doc.add_paragraph()
p.add_run('Что можно отложить: ').bold = True
p.add_run('____________________________________________________________________')

table = doc.add_table(rows=1, cols=4)
table.style = 'Table Grid'
cell_margins(table, top=50, bottom=50)
for i, text in enumerate(['№', 'Где / шаг', 'Что произошло', 'Скриншот / лог']):
    c = table.rows[0].cells[i]
    c.text = ''
    r = c.paragraphs[0].add_run(text)
    r.bold = True
    r.font.size = Pt(8)
    r.font.color.rgb = RGBColor(0xFF, 0xFF, 0xFF)
    shade(c, '1F3D33')
for _ in range(4):
    cells = table.add_row().cells
    for c in cells:
        c.paragraphs[0].add_run(' ')
        c.paragraphs[0].runs[0].font.size = Pt(9)

note(doc, 'Скриншоты и лог: Настройки → Данные → «Открыть лог»; файл NavData/logs/azimut.log. '
           'Для релиза 0.10.0 подпись APK должна быть b372bcde…ffa7.', RED)

# Final signature
p = doc.add_paragraph()
p.paragraph_format.space_before = Pt(12)
p.add_run('Проверил: ____________________     Дата: ____.__.2026     Подпись: ____________________').font.size = Pt(9)

doc.save(r'D:\1_My_Project\Azimut\Source\docs\Полевой-чеклист-0.10.0.docx')
print('saved docx')
