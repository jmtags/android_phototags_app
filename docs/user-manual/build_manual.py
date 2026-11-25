"""Generate the operator PDFs. Only document artwork is drawn; app files are read-only."""
from pathlib import Path
from xml.sax.saxutils import escape
import json
import shutil
from reportlab.pdfgen import canvas
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.lib.styles import ParagraphStyle
from reportlab.platypus import Paragraph, Table, TableStyle
from reportlab.lib.utils import ImageReader

ROOT = Path(__file__).resolve().parents[2]
OUT = Path(__file__).resolve().parent
VERSION = '0.2.109 (120)'
DATE = '25 November 2026'
W, H = A4
M, CW = 44, W - 88
NAVY = colors.HexColor('#111827')
BLUE = colors.HexColor('#315BFF')
PINK = colors.HexColor('#F5368B')
TEAL = colors.HexColor('#008B79')
INK = colors.HexColor('#273349')
MUTED = colors.HexColor('#627089')
PALE = colors.HexColor('#F1F5FC')
LINE = colors.HexColor('#DCE4F0')
WHITE = colors.white
for name, file in [('Segoe', 'segoeui.ttf'), ('Segoe-Bold', 'segoeuib.ttf'), ('Segoe-Italic', 'segoeuii.ttf')]:
    pdfmetrics.registerFont(TTFont(name, str(Path('C:/Windows/Fonts') / file)))
pdfmetrics.registerFontFamily('Segoe', normal='Segoe', bold='Segoe-Bold', italic='Segoe-Italic', boldItalic='Segoe-Bold')

SHOT = ROOT / 'promo/assets/edited_12.png'
STICKER = ROOT / 'promo/assets/edited_24.png'
SIGN = ROOT / 'promo/assets/edited_42.png'
SHEET = ROOT / 'PhotoTags-A4-Newspaper-Layouts-0.2.107.png'
c = None
TOTAL = 27
PAGE = 0
AUDIT = []

def text(txt, x, y, width=CW, size=10.6, color=INK, leading=None, bold=False):
    style = ParagraphStyle('p', fontName='Segoe-Bold' if bold else 'Segoe', fontSize=size,
                           leading=leading or size * 1.42, textColor=color, spaceAfter=0)
    p = Paragraph(txt, style)
    _, h = p.wrap(width, H)
    assert y + h <= 778, (PAGE, txt[:80], y + h)
    p.drawOn(c, x, H - y - h)
    AUDIT.append({'page': PAGE, 'bottom': round(y + h, 2), 'text': txt[:70]})
    return y + h

def para(txt, y, size=10.6):
    return text(txt, M, y, size=size) + 12

def label(txt, x, y, color=BLUE, size=9):
    return text(escape(txt.upper()), x, y, CW, size, color, bold=True)

def page(number, section, title, subtitle='', absolute=False):
    global PAGE
    if TOTAL == 27 and not absolute and number >= 6:
        number += 6
    PAGE = number
    c.setFillColor(WHITE); c.rect(0, 0, W, H, fill=1, stroke=0)
    c.bookmarkPage(f'p{number}')
    c.addOutlineEntry(title, f'p{number}', 0, False)
    label('PhotoTags / Operator guide', M, 26, MUTED, 8)
    c.setFillColor(BLUE); c.rect(M, H - 54, 42, 3, fill=1, stroke=0)
    label(section, M, 72)
    y = text(title, M, 92, CW, 26, NAVY, 31, True) + 10
    if subtitle:
        y = text(subtitle, M, y, CW, 10.5, MUTED) + 19
    c.setStrokeColor(LINE); c.line(M, 45, W - M, 45)
    c.setFillColor(MUTED); c.setFont('Segoe', 8)
    c.drawString(M, 30, f'PhotoTags Android {VERSION}  |  {DATE}')
    c.drawRightString(W - M, 30, f'{number:02d} / {TOTAL:02d}')
    return y

def end():
    c.showPage()

def note(title, body, y, x=M, width=CW, accent=BLUE):
    style = ParagraphStyle('n', fontName='Segoe', fontSize=10.2, leading=14.2, textColor=INK)
    p = Paragraph(body, style); _, h = p.wrap(width - 30, H)
    height = h + 49
    assert y + height <= 778, (PAGE, title, y + height)
    c.setFillColor(PALE); c.roundRect(x, H - y - height, width, height, 9, fill=1, stroke=0)
    c.setFillColor(accent); c.roundRect(x, H - y - height, 4, height, 2, fill=1, stroke=0)
    text(escape(title), x + 15, y + 11, width - 30, 10.6, accent, bold=True)
    p.drawOn(c, x + 15, H - y - 33 - h)
    return y + height + 15

def steps(items, y, x=M, width=CW):
    for i, (title, body) in enumerate(items, 1):
        c.setFillColor(BLUE); c.circle(x + 12, H - y - 13, 12, fill=1, stroke=0)
        c.setFillColor(WHITE); c.setFont('Segoe-Bold', 10); c.drawCentredString(x + 12, H - y - 17, str(i))
        z = text(escape(title), x + 38, y, width - 38, 11, NAVY, bold=True) + 4
        z = text(body, x + 38, z, width - 38, 10.3) + 15
        y = max(z, y + 44)
    return y

def table(headers, rows, y, widths=None, size=9.7, padding=9):
    widths = widths or [CW / len(headers)] * len(headers)
    body_style = ParagraphStyle('cell', fontName='Segoe', fontSize=size, leading=size * 1.34, textColor=INK)
    head_style = ParagraphStyle('head', fontName='Segoe-Bold', fontSize=size, leading=size * 1.3, textColor=WHITE)
    data = [[Paragraph(escape(h), head_style) for h in headers]]
    data += [[Paragraph(str(v), body_style) for v in row] for row in rows]
    t = Table(data, colWidths=widths)
    t.setStyle(TableStyle([
        ('BACKGROUND', (0, 0), (-1, 0), NAVY), ('VALIGN', (0, 0), (-1, -1), 'TOP'),
        ('LEFTPADDING', (0, 0), (-1, -1), 10), ('RIGHTPADDING', (0, 0), (-1, -1), 10),
        ('TOPPADDING', (0, 0), (-1, -1), padding), ('BOTTOMPADDING', (0, 0), (-1, -1), padding),
        ('ROWBACKGROUNDS', (0, 1), (-1, -1), [PALE, WHITE]),
        ('LINEBELOW', (0, 0), (-1, 0), .5, NAVY),
        ('LINEBELOW', (0, 1), (-1, -1), .4, LINE),
    ]))
    _, h = t.wrap(CW, H)
    assert y + h <= 778, (PAGE, 'table', y + h)
    t.drawOn(c, M, H - y - h)
    AUDIT.append({'page': PAGE, 'bottom': round(y + h, 2), 'text': 'table'})
    return y + h + 15

def screenshot(path, x, y, width, caption):
    image = ImageReader(str(path)); iw, ih = image.getSize(); height = width * ih / iw
    c.setFillColor(NAVY); c.roundRect(x - 4, H - y - height - 4, width + 8, height + 8, 9, fill=1, stroke=0)
    c.drawImage(image, x, H - y - height, width, height, mask='auto')
    return text(caption, x, y + height + 12, width, 8.1, MUTED) + 10

def tile(row, col, x, y, width, height):
    # Clip placed artwork in the PDF; source PNG is never modified.
    image = ImageReader(str(SHEET)); iw, ih = image.getSize()
    sx, sy, sw, sh = 20 + col * 640, 58 + row * 935, 620, 877
    scale = min(width / sw, height / sh)
    dw, dh = sw * scale, sh * scale
    dx = x + (width - dw) / 2
    c.saveState()
    clip = c.beginPath(); clip.rect(dx, H - y - dh, dw, dh); c.clipPath(clip, stroke=0, fill=0)
    c.drawImage(image, dx - sx * scale, H - y - dh - (ih - sy - sh) * scale,
                iw * scale, ih * scale, mask='auto')
    c.restoreState()
    return y + dh

def small_card(title, body, x, y, width, height=100, accent=BLUE):
    c.setFillColor(PALE); c.roundRect(x, H - y - height, width, height, 9, fill=1, stroke=0)
    z = text(escape(title), x + 14, y + 12, width - 28, 11, accent, bold=True) + 7
    bottom = text(body, x + 14, z, width - 28, 10)
    assert bottom <= y + height - 9, (PAGE, title, bottom, y + height)

def cover():
    global PAGE
    PAGE = 1
    c.bookmarkPage('p1'); c.addOutlineEntry('PhotoTags operator manual', 'p1', 0, False)
    c.setFillColor(NAVY); c.rect(0, 0, W, H, fill=1, stroke=0)
    c.setFillColor(BLUE); c.rect(0, H - 10, W, 10, fill=1, stroke=0)
    label('ANDROID APP / USER EDITION', M, 43, colors.HexColor('#AEBEFF'))
    text('PhotoTags', M, 75, CW, 48, WHITE, 55, True)
    text('User manual &amp;<br/>recommended settings', M, 149, CW, 29, WHITE, 36, True)
    text('Set up. Capture. Decorate. Print.', M, 241, CW, 13, colors.HexColor('#D2D9E8'))
    c.setFillColor(WHITE); c.roundRect(M, 97, CW, 448, 14, fill=1, stroke=0)
    screenshot(SHOT, M + 21, 316, 150, 'Recorded receipt UI. Demo photo composited.')
    tile(0, 3, M + 220, 324, 250, 332)
    text('Four booth modes.<br/>One practical operator guide.', M + 218, 673, 265, 13, NAVY, 18, True)
    c.setFillColor(WHITE); c.setFont('Segoe', 10)
    c.drawString(M, 61, f'Version {VERSION}  |  {DATE}')
    c.setFillColor(colors.HexColor('#CBD5E1')); c.setFont('Segoe', 8.8)
    c.drawString(M, 39, 'Expanded edition: branding, Admin templates, booth modes and event checklists.')
    end()

def contents():
    y = page(2, 'START HERE', 'Table of contents', 'Tap a topic to jump to its page, or use the PDF bookmarks.')
    topics = [(3, 'First setup'), (4, 'Equipment and connections'), (5, 'Admin and mode setup'),
              (6, 'Branding: step-by-step setup'), (7, 'Branding: illustrated controls'),
              (8, 'Photobooth: Admin template setup'), (9, 'Photobooth: editor and layers'),
              (10, 'Receiptbooth: Admin template setup'), (11, 'Receiptbooth: editor and text'),
              (12, 'Recommended settings'), (13, 'Camera and lighting'), (14, 'Inkjet printer settings'),
              (15, 'Thermal printer settings'), (16, 'Photobooth customer flow'), (17, 'Receiptbooth customer flow'),
              (18, 'Decorating and photo placement'), (19, 'ID Photo'), (20, 'Newspaper designs'),
              (21, 'Newspaper workflow'), (22, 'Payments and pricing'), (23, 'Mode-specific vouchers'),
              (24, 'Downloads, reprints and offline use'), (25, 'Troubleshooting'),
              (26, 'Event checklist'), (27, 'Support and references')]
    colw = (CW - 30) / 2
    for i, (p, title) in enumerate(topics):
        x = M + (i // 13) * (colw + 30); top = y + (i % 13) * 30
        text(f'{p:02d}', x, top, 25, 10.5, BLUE, bold=True)
        text(escape(title), x + 30, top, colw - 30, 10.2)
        c.linkRect('', f'p{p}', (x, H - top - 29, x + colw, H - top + 2), relative=0, thickness=0)
    y += 408
    y = note('About this expanded edition', 'For PhotoTags Android 0.2.109. Recorded receipt screens and newspaper renders are labelled. The new Branding and Admin editor panels are illustrations based on the app controls, not device screenshots. This is the Android guide; it does not describe a desktop, iOS or web release.', y, accent=TEAL)
    text('Recommended settings are starting points. Confirm paper size, framing, payment and physical output on your own equipment before an event.', M, y, CW, 10.2, MUTED)
    end()

def first_setup():
    y = page(3, 'QUICK START', 'Your first working session', 'Complete these steps before serving customers.')
    y = steps([
        ('Install or update PhotoTags', 'Use the PhotoTags APK supplied through your official PhotoTags channel. Android 8.0 or later and compatible hardware are required. Updating the installed app retains its local settings; do not uninstall or clear app data to update.'),
        ('Establish license access online', 'Open <b>Admin &gt; License</b>. Activate the supplied key or use <b>Activate License</b>. Return after payment and tap <b>Check License</b> until the app confirms access. Keep the payment reference if it remains pending.'),
        ('Connect your equipment', 'Power the printer, load the correct paper and connect USB OTG or a paired thermal Bluetooth printer. Allow the camera, USB and Nearby devices permissions requested for your setup.'),
        ('Configure each booth mode', 'Open <b>Admin &gt; Session</b>, choose the mode under <b>Configure Mode</b>, then complete Quick Setup. Set its printer, template and retry preferences. Repeat for every mode you will offer.'),
        ('Set the customer menu and payment', 'Enable the desired choices in <b>Customer Mode Menu</b>. In <b>Payments</b>, check prices and enabled payment methods. Assign a mode to old vouchers before accepting them.'),
        ('Run a full rehearsal', 'Make one complete customer session per enabled mode. Check capture, framing, payment, paper output and download. Restart the app and confirm the saved setup before opening.'),
    ], y)
    note('Protect the booth', 'If unchanged, the default Admin PIN is <b>123456</b>. Set your own PIN in <b>Admin &gt; Security</b>. Keep it with the operator, not on the customer-facing checklist.', y, accent=PINK)
    end()

def equipment():
    y = page(4, 'EQUIPMENT', 'Build a stable booth', 'Choose the exact device profile already present in PhotoTags.')
    y = table(['Component', 'Options in this app', 'Practical starting point'], [
        ['Android device', 'Android 8.0+; USB host/OTG for wired devices', 'A stable stand, sufficient battery/power and a tested OTG arrangement.'],
        ['Photo camera', 'Android Camera; USB Webcam; Canon EOS 450D; Canon EOS M50', 'Start with Android Camera. Use external cameras only after a complete capture test.'],
        ['Inkjet profiles', 'Canon PIXMA G1010; Epson L18050; Epson L3210; Epson L121', 'Select the exact model. L121 is labelled experimental in the app.'],
        ['Thermal profiles', 'Deli ES423 Thermal; VOZY G80 / ESC/POS 80mm', 'Use the model and roll width matching the actual printer.'],
        ['Payment equipment', 'PhotoTags-Coin; local vouchers; online QR Ph', 'Keep printer Bluetooth and coin-reader pairing distinct.'],
    ], y, [100, 200, CW - 300])
    label('CONNECTION MAP — ILLUSTRATION', M, y); y += 23
    small_card('Shared camera', 'The camera source and countdown are shared across booth modes.', M, y, 157, 100)
    small_card('Android + PhotoTags', 'Load a saved output profile when a customer chooses a booth mode.', M + 174, y, 158, 100, TEAL)
    small_card('Mode printer', 'USB inkjet, USB thermal or Bluetooth thermal, as configured.', M + 349, y, 158, 100)
    y += 119
    y = para('If several USB devices are needed, test the complete OTG/hub/power arrangement together. Printer detection alone does not prove that an external camera and printer can operate together on that Android device.', y)
    note('Bluetooth scope', 'Thermal printing uses Bluetooth Classic serial (SPP). A BLE-only printer is not supported by this connection method. Pair and select the printer in PhotoTags; pairing in Android alone is not the final setup step.', y)
    end()

def admin():
    y = page(5, 'ADMIN', 'Configure modes with confidence', 'Admin > Session > Configure Mode')
    y = steps([
        ('Select the booth mode to configure', 'Choosing a mode opens its Quick Setup wizard. Set up every mode separately, even when two modes use the same physical printer.'),
        ('Work through the four steps', '<b>Camera</b> → <b>Printer</b> → <b>Template and Retry</b> → <b>Payment</b>. Newspaper ends with <b>Payment and Session</b>.'),
        ('Understand saving', 'Quick Setup selections save automatically, including when you tap Exit or Android Back. For ordinary Admin controls, use <b>Save Settings</b> when you finish; do not assume every Admin panel autosaves.'),
        ('Choose what guests can see', 'In <b>Customer Mode Menu</b>, enable Photobooth, Receiptbooth, ID Photo and/or Newspaper Booth. With one enabled mode, Start opens it directly; with several, guests see the chooser.'),
    ], y)
    y = table(['Shared between modes', 'Saved for the selected mode'], [
        ['Camera source and camera timer', 'Printer model and USB/Bluetooth output choice'],
        ['Kiosk screen orientation and branding', 'Paper/media, print orientation and color adjustments'],
        ['Coin/voucher/QR payment method switches', 'Mode-specific prices and mode-specific voucher restrictions'],
        ['Cute-icon group visibility', 'Retake/decoration preferences and applicable templates'],
    ], y, [CW / 2, CW / 2])
    note('Two different orientations', 'The screen orientation controls how guests use the device. <b>Print orientation</b> controls the paper layout. Check both when switching between portrait and landscape setups.', y, accent=TEAL)
    end()

def branding_setup():
    y = page(6, 'BRANDING / SETUP', 'Make the landing page your own',
             'Admin > Branding — this is the customer welcome screen.', absolute=True)
    y = steps([
        ('Enter your business name and tagline', 'In <b>Landing Page Branding</b>, fill in <b>Business name</b> and <b>Tagline</b>. Use a short name and one clear welcome line so they remain readable on the kiosk.'),
        ('Choose the two text colors', 'Under <b>Landing Text Colors</b>, choose <b>Business name color</b> and <b>Tagline color</b>. Check contrast against your actual background rather than choosing a color in isolation.'),
        ('Choose a background image', 'Under <b>Landing Background &gt; Background image</b>, tap <b>Choose</b> and select the event image from Android’s file picker. Match the device orientation and keep important artwork away from edges that may crop.'),
        ('Set the Dark overlay', 'Start with the app’s <b>54%</b> default. Increase the overlay if the picture makes the name, tagline or Start action hard to read. Judge it on the real kiosk screen.'),
        ('Choose your logo', 'Under <b>Landing Logo &gt; Logo</b>, tap <b>Choose</b>. A clean PNG with a transparent surround is a useful starting asset. <b>Remove</b> returns to the default animated Taggy logo; removing the background restores the default dark landing background.'),
        ('Save and test the welcome screen', 'Use <b>Save Settings</b>, leave Admin and check the landing screen. Tap Start, return, then restart the app and confirm the chosen images and wording are still available.'),
    ], y)
    note('Screen branding and print branding are separate', 'Changing the welcome-screen logo or business name does <b>not</b> place it automatically on printed pages. Add the desired event wording/logo to the Photobooth or Receiptbooth template artwork separately. Branding also does not rename your paired payment account.', y, accent=TEAL)
    end()


def branding_visual():
    y = page(7, 'BRANDING / VISUAL GUIDE', 'From controls to welcome screen',
             'Illustration based on app labels — not an Android device screenshot.', absolute=True)
    label('EXAMPLE ADMIN VALUES', M, y); label('ILLUSTRATIVE LANDING PREVIEW', M + 274, y)
    top = y + 25
    c.setFillColor(PALE); c.roundRect(M, H - top - 338, 233, 338, 10, fill=1, stroke=0)
    fields = [('Business name', 'Your Event Booth'), ('Tagline', 'Moments worth keeping'),
              ('Background image', 'Choose / Remove'), ('Dark overlay', '54% starting value'),
              ('Logo', 'Choose / Remove')]
    for i, (title, value) in enumerate(fields):
        z = top + 14 + i * 62
        text(escape(title), M + 13, z, 207, 9.5, BLUE, bold=True)
        c.setFillColor(WHITE); c.roundRect(M + 12, H - z - 45, 209, 27, 5, fill=1, stroke=0)
        text(escape(value), M + 21, z + 23, 190, 10.2)
    px = M + 274
    c.setFillColor(NAVY); c.roundRect(px, H - top - 338, 233, 338, 14, fill=1, stroke=0)
    c.setFillColor(colors.HexColor('#253A74')); c.circle(px + 185, H - top - 72, 72, fill=1, stroke=0)
    c.setFillColor(colors.HexColor('#493A68')); c.circle(px + 43, H - top - 260, 74, fill=1, stroke=0)
    c.setFillColor(WHITE); c.circle(px + 116, H - top - 78, 34, fill=1, stroke=0)
    c.setFillColor(NAVY); c.setFont('Segoe-Bold', 9); c.drawCentredString(px + 116, H - top - 81, 'YOUR LOGO')
    text('Your Event Booth', px + 25, top + 143, 185, 19, WHITE, 24, True)
    text('Moments worth keeping', px + 25, top + 199, 185, 11, WHITE)
    c.setFillColor(BLUE); c.roundRect(px + 26, H - top - 293, 181, 43, 8, fill=1, stroke=0)
    text('Start', px + 99, top + 260, 67, 12, WHITE, bold=True)
    y = top + 352
    y = table(['Asset or control', 'How to prepare and check it'], [
        ['Background', 'Use artwork suited to the kiosk orientation. Keep the subject near the center and preview any cropping.'],
        ['Logo', 'Use a clearly readable mark with a transparent surround if appropriate. Keep the selected file available after setup.'],
        ['Text / overlay', 'Put changeable name/tagline text in the fields. Check contrast and the Start action in venue lighting.'],
    ], y, [140, CW - 140], 9.8, 6)
    note('Final branding check', 'After saving, check the event’s screen orientation and restart. If the logo is small or clipped, simplify the asset or adjust its surrounding space before choosing it again.', y, accent=TEAL)
    end()


def photobooth_admin():
    y = page(8, 'PHOTOBOOTH / ADMIN TEMPLATE', 'Build a fixed Photobooth design',
             'Admin > Session: configure Photobooth, then Admin > Photobooth Layout.', absolute=True)
    y = steps([
        ('Confirm paper and print orientation first', 'Configure Photobooth’s printer in <b>Admin &gt; Print</b>. Choose the real paper and intended print orientation before positioning the four windows.'),
        ('Open the custom template editor', 'In <b>Photobooth Layout</b>, scroll to the custom background/frame editor. Use <b>Upload Background</b> for your own artwork, or the editor’s <b>grid icon</b> (<b>Choose existing template background</b>) to start with bundled artwork.'),
        ('Position all four photo windows', 'Under <b>Edit Target</b>, choose <b>Photo Frames</b>. Select Frame 1–4. Drag a window to move it, drag its resize handle or pinch to size it, and use <b>Frame rotation</b> or a two-finger twist for its angle.'),
        ('Set the artwork layer', 'Use <b>Behind photos</b> for a normal opaque background. Use <b>In front</b> only when the foreground artwork has transparent photo openings. Choose <b>Background</b> as Edit Target to move or scale the artwork.'),
        ('Add event decorations if needed', 'The editor’s <b>star icon</b> opens <b>Background Decorations</b> for text/cute icons. In Background edit mode, arrange the added items clear of faces and important borders.'),
        ('Lock, save and rehearse', 'Enable <b>Lock to Admin template</b> to make guests use the custom Admin design. It selects the Custom template. Use <b>Save Settings</b>, run a four-photo customer session, inspect the print and reopen the saved design.'),
    ], y)
    note('A default layout is different from an Admin lock', '<b>Photobooth Template</b> chooses the default. <b>Visible in Photobooth Mode</b> controls the guest choices when unlocked. <b>Lock to Admin template</b> uses the custom editor layout. Leaving only a built-in default selected does not configure the custom background/windows for you.', y, accent=TEAL)
    end()


def photobooth_editor():
    y = page(9, 'PHOTOBOOTH / VISUAL GUIDE', 'Frames and artwork are different layers',
             'Illustrated editor guide using bundled artwork — not a device screenshot.', absolute=True)
    label('EXAMPLE: FOUR WINDOWS, BACKGROUND BEHIND PHOTOS', M, y)
    top = y + 25
    iw, ih = 330, 220
    c.drawImage(str(ROOT / 'app/src/main/res/drawable-nodpi/template_4r_floral_garden.png'), M, H - top - ih, iw, ih)
    for i, (fx, fy) in enumerate([(.05, .07), (.51, .07), (.05, .53), (.51, .53)]):
        xx, yy, fw, fh = M + fx * iw, top + fy * ih, .43 * iw, .39 * ih
        c.setFillColor(colors.HexColor('#E7ECF7')); c.rect(xx, H - yy - fh, fw, fh, fill=1, stroke=0)
        c.setStrokeColor(BLUE if i == 0 else MUTED); c.setLineWidth(1.8 if i == 0 else .65)
        c.rect(xx, H - yy - fh, fw, fh, fill=0, stroke=1)
        c.setFillColor(BLUE if i == 0 else MUTED); c.setFont('Segoe-Bold', 10)
        c.drawCentredString(xx + fw / 2, H - yy - fh / 2, f'PHOTO {i + 1}')
        if i == 0:
            c.setFillColor(BLUE); c.rect(xx + fw - 5, H - yy - fh - 1, 6, 6, fill=1, stroke=0)
    tx = M + 349
    text('<b>1 / Photo Frames</b><br/>Move or resize the selected blue window. The small corner square illustrates the resize handle.', tx, top + 2, CW - 349, 10.1)
    text('<b>2 / Background</b><br/>Move or scale the artwork and arrange decorations without changing the photo windows.', tx, top + 106, CW - 349, 10.1)
    y = top + 234
    y = text('Bundled Floral Garden background with drawn window annotations. The illustrated frame guides are not part of the finished print.', M, y, CW, 8.8, MUTED) + 16
    y = table(['Control', 'Use it for'], [
        ['Photo Frames / Frame 1–4', 'Selecting the window to position. Photobooth still captures four photos.'],
        ['Frame rotation', 'Rotating a selected window; use zero for a straight, easy-to-align baseline.'],
        ['Background Layer', '<b>Behind photos</b>: opaque artwork below the photos. <b>In front</b>: transparent openings are needed so the art does not cover faces.'],
        ['Reset Frames / Save Settings', 'Reset Frames restores starting window positions; recheck alignment. Save Settings retains the Admin design.'],
    ], y, [153, CW - 153], 9.7, 7)
    note('Prepare the artwork to fit the page', 'For a 4R artwork file at 300 pixels/inch, a useful design size is <b>1200 × 1800</b> portrait or <b>1800 × 1200</b> landscape. These are design guidelines, not upload limits. Keep text/logos inside the preview’s usable area and verify the physical print margins.', y, accent=TEAL)
    end()


def receipt_admin():
    y = page(10, 'RECEIPTBOOTH / ADMIN TEMPLATE', 'Create the receipt guests will use',
             'Configure Receiptbooth, then open Admin > Receipt Layout.', absolute=True)
    y = steps([
        ('Select the real thermal printer first', 'Configure Receiptbooth’s printer and USB/Bluetooth connection. Its print width affects the receipt preview, so select the correct profile before designing.'),
        ('Choose a starting background', 'Tap <b>Choose Built-in Template</b> to load an editable built-in design, or <b>Upload Picture</b> to use your own image. Uploaded artwork can be moved/scaled; built-in artwork stays fixed behind its photo frames.'),
        ('Set the number of captured photos', 'Under <b>Frames</b>, choose <b>1–4</b>. This is the photo count in the receipt, not the number of physical copies. Select a Frame number, then move or resize that window in the preview.'),
        ('Personalize words and decorations', 'For a built-in design, edit the available fields under <b>Template Text</b>. A blank field removes that line. <b>Apply Text</b> refreshes the preview; <b>Reset Text</b> restores its wording. For added text, use <b>Stickers and Text &gt; Add text &gt; Add</b>.'),
        ('Choose the guest access and copies', 'Keep <b>Lock to admin template</b> on when guests must use this design. Loading or editing a design can enable the lock, so verify it. <b>Print Copies</b> is the maximum physical quantity guests may select; it does not change Frames.'),
        ('Save and test a customer receipt', 'Use <b>Save Settings</b>. Typed built-in wording is included even without Apply Text first. Reopen Receipt Layout, run the full capture/print flow and verify the final wording, photo crop and paper width.'),
    ], y)
    note('The lock changes the opening flow', 'With the Admin receipt template locked, customers skip their template selector. The normal payment gate still runs when required, then capture uses the saved Admin layout/frame count. The locked start uses the existing one-print starting quantity. Guest signing/icons depend on the enabled decoration page.', y, accent=TEAL)
    end()


def receipt_editor():
    y = page(11, 'RECEIPTBOOTH / VISUAL GUIDE', 'Edit the window, artwork or wording',
             'Illustrative control map for an uploaded design — not a device screenshot.', absolute=True)
    top = y + 10
    px, pw, ph = M + 14, 155, 300
    c.setFillColor(WHITE); c.setStrokeColor(INK); c.setLineWidth(.8)
    c.rect(px, H - top - ph, pw, ph, fill=1, stroke=1)
    text('YOUR EVENT', px + 13, top + 14, pw - 26, 13, NAVY, bold=True)
    text('Two-photo example', px + 13, top + 36, pw - 26, 8, MUTED)
    for i in range(2):
        fy = top + 66 + i * 100
        c.setFillColor(PALE); c.setStrokeColor(BLUE if i == 0 else MUTED)
        c.rect(px + 13, H - fy - 85, pw - 26, 85, fill=1, stroke=1)
        text(f'PHOTO {i + 1}', px + 41, fy + 34, pw - 54, 10, BLUE, bold=True)
    text('Thank you for celebrating!', px + 13, top + 271, pw - 26, 7.5, INK)
    tx, tw = M + 198, CW - 198
    z = text('<b>Photo Frames</b><br/>Choose Frame 1–4 to edit the corresponding window. Move/resize that window; do not change the whole background just to change one photo opening.', tx, top, tw, 10.3) + 16
    z = text('<b>Background</b><br/>For uploaded artwork, drag or pinch the picture and arrange its added text/stickers. For a loaded built-in design, the editor offers Photo Frames only; use its supported Template Text fields for wording.', tx, z, tw, 10.3) + 16
    z = text('<b>Background Layer</b><br/>Choose Behind photos for opaque artwork. In front is for uploaded overlays with transparent photo openings. Built-in artwork stays behind the frames.', tx, z, tw, 10.3) + 16
    y = max(top + ph, z) + 18
    y = table(['Task', 'Control and result'], [
        ['Adjust the capture count', '<b>Frames 1–4</b>. Re-check the artwork/window alignment after changing the count.'],
        ['Correct an edit', '<b>Undo / Redo</b> above the receipt preview. <b>Reset Frames</b> restores positions for the current starting design.'],
        ['Edit built-in wording', '<b>Template Text</b> fields; Apply Text refreshes the preview and Save Settings persists it. Each built-in design keeps its own edited wording.'],
        ['Use wording on an uploaded picture', 'Words baked into the picture are not editable as Template Text fields. Edit the original artwork externally or add an appropriate separate text decoration.'],
    ], y, [150, CW - 150], 9.6, 7)
    note('Finish with a real test', 'Use short, high-contrast wording for thermal output. Keep text and faces within the print guides. Save, reopen, restart and print one session; confirm the new wording and frame count survive before enabling the booth for guests.', y, accent=TEAL)
    end()


def settings(number=6):
    y = page(number, 'KEEP THIS PAGE HANDY', 'Recommended starting settings', 'A repeatable baseline, then one change at a time after a test print.')
    y = table(['Setting', 'Start with', 'When to change it'], [
        ['Camera timer', '<b>5 seconds</b>', 'Use 3 seconds for a fast staffed booth; 10 seconds when groups need more time.'],
        ['Retake retries', '<b>1 retry</b>', 'Increase only when your event flow needs more retakes.'],
        ['Inkjet speed', '<b>Balanced Photo</b>', 'Try High Photo after a successful baseline print when slower output is acceptable.'],
        ['Color adjustments', '<b>App defaults: 22 / 24 / 4</b><br/>Brightness / Vibrance / Contrast', 'These are the app defaults, not neutral zero settings. Adjust only after checking lighting and the printed result.'],
        ['Epson placement', '<b>Horizontal 0; Vertical 0</b>', 'Calibrate only if a complete test page is consistently shifted.'],
        ['G80 photo lightness', '<b>Lighter photos</b>', 'Natural for a pale result; Lightest photos when dark facial details still merge.'],
        ['Bluetooth thermal', '<b>Quality (slower)</b>', 'Try Fast only after reliable full-page output on that printer.'],
        ['Decoration', '<b>Enabled</b>', 'Disable where supported if a faster event flow is more important than signing/icons.'],
    ], y, [118, 178, CW - 296], 9.2, 6)
    y = table(['Mode', 'Paper / output baseline'], [
        ['Photobooth', '4R (4 × 6 in), matching photo-paper type, Balanced Photo, a tested inkjet.'],
        ['Receiptbooth', 'Correct thermal roll/profile; start with one physical print. G80: Lighter photos.'],
        ['ID Photo', 'A measured 1 × 1 or 2 × 2 inch layout; match actual paper and verify size with a ruler.'],
        ['Newspaper Booth', 'A4 bond paper; Plain paper; Portrait; balanced quality; bordered output. Fixed by this mode.'],
    ], y, [118, CW - 118], 9.2, 6)
    note('Paper and borderless come first', 'L3210: 4R photo/ID; compare bordered and borderless. L121: manufacturer-approved paper and a bordered start. Newspaper: A4 with safe margins. [1][2] Hardware references are listed in the full manual.', y, accent=TEAL)
    end()

def camera():
    y = page(7, 'PHOTO QUALITY', 'Camera and lighting', 'A good capture improves both thermal and inkjet output.')
    y = table(['Control', 'Recommended approach'], [
        ['Camera choice', 'Android Camera is the simplest starting point. Use USB Webcam or the exact Canon EOS option only when that camera passes a live-view and capture rehearsal.'],
        ['Position', 'Keep the camera near eye level and the device steady. Mark where guests stand so framing is repeatable.'],
        ['Light', 'Use even front lighting. Avoid a bright window behind guests and strong overhead shadows.'],
        ['Framing', 'Allow space above the head and around the sides. A narrow receipt frame or a multi-shot newspaper can crop differently from live view.'],
        ['Consistency', 'Keep subject distance, camera angle and lighting stable. Test a light and a dark part of the scene before the event.'],
        ['Permission', 'Allow camera access. For external devices, also allow the USB permission prompt and confirm the correct camera source.'],
    ], y, [112, CW - 112])
    y = note('Suggested countdown', '<b>5 seconds</b> is a practical event starting point. Available choices are 3, 5 and 10 seconds. One retry usually gives guests a second chance without slowing every session.', y)
    y = para('<b>Dark thermal faces?</b> Improve front lighting before making large brightness changes. On a G80, use the dedicated photo-lightness presets (page 15); they cannot recover detail that was already black in the captured photo.', y)
    note('Separate voucher camera', 'Voucher scanning uses its own payment scanning view and camera switch. Changing the voucher scanner camera does not change your selected photo-capture camera.', y, accent=TEAL)
    end()

def inkjet():
    y = page(8, 'PRINTER SETTINGS', 'Inkjet: paper, fit and quality', 'Admin > Print — confirm the mode name at the top before changing settings.')
    y = table(['Profile', 'Recommended first test', 'Important check'], [
        ['Epson L3210', '4R photo/ID; correct paper type; Balanced Photo; X/Y offsets 0.', 'Compare Borderless 4R on/off. The complete composition is centered; white space designed into a template remains white.'],
        ['Epson L121', 'Exact L121 profile; bordered output; actual supported paper.', 'Experimental app profile. Epson lists A4/Letter/Legal and margins; do not treat a visible app option as guaranteed 4R/media support. [2]'],
        ['Epson L18050', 'Exact model; 4R photo/ID profile; matching media; Balanced Photo.', 'Do a fresh session and a saved-photo reprint before enabling the mode for guests.'],
        ['Canon PIXMA G1010', 'Exact model; actual sheet size; matching Plain/Glossy/Matte setting.', 'Keep the whole layout visible. Manufacturer borderless capability does not remove PhotoTags template or safety margins. [3]'],
    ], y, [108, 177, CW - 285], 9.6)
    y = steps([
        ('Load the actual paper you selected', '4R is <b>4 × 6 inches</b>; A4 is <b>210 × 297 mm</b>. Match the media setting to the paper and printer instructions.'),
        ('Print one normal session first', 'Inspect centering, clipped edges, skin tones and the bottom of the page. For ID Photo, measure the actual portrait dimensions.'),
        ('Raise quality only after the baseline works', 'Balanced Photo is the event starting point. L3210 High Photo sends about four times the raster data of Balanced; allow more processing/transfer time. Do not keep tapping Print while a job is uncertain.'),
    ], y)
    note('A4 newspapers are bordered', 'L3210 supports borderless photos up to 4R according to Epson [1]. Newspaper Booth uses A4 plain paper with margins, even on printers with broader manufacturer borderless support.', y, accent=TEAL)
    end()

def thermal():
    y = page(9, 'PRINTER SETTINGS', 'Thermal: a clean, readable receipt', 'Use the exact model, connection and roll width before tuning the photo.')
    y = steps([
        ('Choose the thermal profile', '<b>VOZY G80 / ESC/POS 80mm</b> is the G80/80mm choice. Deli ES423 uses the app’s narrower thermal profile. The profile must match the actual printer and paper.'),
        ('USB cable setup', 'Connect through OTG and allow USB access. If a G80 reports a generic USB name, enable <b>Use VOZY G80 photo settings</b> only for that G80. Do not apply it to another printer merely because it uses an 80mm roll.'),
        ('Bluetooth setup', 'Pair the printer in Android, then open <b>Admin &gt; Print &gt; Thermal Connection &gt; Bluetooth &gt; Select Bluetooth printer</b>. Select the printer, not PhotoTags-Coin. Start with <b>Quality (slower)</b> and run <b>Print Bluetooth test</b>.'),
    ], y)
    y = table(['G80 PHOTO LIGHTNESS', 'Choose it when'], [
        ['<b>Natural</b>', 'The Lighter preset looks too pale and you want more original midtone coverage.'],
        ['<b>Lighter photos — start here</b>', 'You want a balanced first print, especially for faces.'],
        ['<b>Lightest photos</b>', 'Dark hair, clothes or facial shadows still merge into a solid dark area.'],
    ], y, [195, CW - 195])
    y = para('Use the same saved photo and the same roll to compare presets. Change one setting at a time. PhotoTags cannot increase the printer’s physical resolution. Thermal paper output is monochrome even if a screen decoration appears colored.', y)
    note('If regular lines or missing bands appear', 'Confirm the exact printer/profile and stable power, then compare a test image over USB and Bluetooth. Keep the chosen connection fixed while printing. A completed data send alone does not prove that a full paper copy was produced.', y, accent=TEAL)
    end()

def photobooth():
    y = page(10, 'CUSTOMER FLOW', 'Photobooth', 'Four photos, a creative layout and a finished keepsake.')
    y = steps([
        ('Start and choose Photobooth', 'If several modes are enabled, choose Photobooth from the menu. If it is the only enabled mode, it opens directly.'),
        ('Complete payment when enabled', 'Use the displayed payment method and amount. A voucher must be assigned to <b>Photobooth</b>.'),
        ('Take four photos', 'Follow each countdown and remain in position between shots. The app continues through the four-photo sequence.'),
        ('Choose or review the layout', 'Available layouts depend on Admin visibility and template locks. Some configurations combine template selection with decoration.'),
        ('Sign, decorate and print', 'If enabled, add a signature/cute icons, review the crop and print. Use Retry only within the configured limit. Wait for the finished-session screen.'),
        ('Download when offered', 'If download upload is enabled and succeeds, guests can scan the download QR with their own phone. Then begin a new session from the landing screen.'),
    ], y)
    y = note('Suggested event setup', 'Start with a tested 4R inkjet layout, Balanced Photo, a 5-second timer and one retry. Keep a limited, clear set of templates visible so customers can choose quickly.', y)
    note('Locked or simplified flows', 'Admin can lock a default layout or disable supported decoration steps. Guests may therefore see fewer screens than the full flow described above.', y, accent=TEAL)
    end()

def receipt():
    y = page(11, 'CUSTOMER FLOW', 'Receiptbooth', 'A compact thermal keepsake with flexible decoration.')
    shot_bottom = screenshot(SHOT, M, y, 180, 'Recorded receipt screen with a composited demo portrait. Earlier UI shown; button positions may differ.')
    x = M + 208; width = CW - 208
    z = steps([
        ('Choose the design', 'Start → Receiptbooth. Choose the offered template when the Admin layout is unlocked.'),
        ('Choose copies and pay', 'For paid unlocked sessions, choose the number of physical prints before capture. The total is price per print × copies.'),
        ('Take the photo sequence', 'The selected design or Admin layout controls the frame count. Follow the countdowns.'),
        ('Decorate', 'Adjust photo placement, add Cute Icons and sign when the decoration page is enabled.'),
        ('Print Receipt', 'Check the final crop and print count. Wait for printing and the download screen.'),
    ], y, x, width)
    y = max(z, shot_bottom) + 4
    note('When the Admin receipt template is locked', 'The design selector is skipped. Start proceeds to payment when required, then capture, using the saved Admin layout and its frame count. The locked start uses the existing one-print starting quantity.', y, accent=TEAL)
    end()

def decorating():
    y = page(12, 'ON-SCREEN TOOLS', 'Place photos, icons and signatures', 'Switch tools deliberately so a gesture changes the right object.')
    bottom1 = screenshot(STICKER, M + 8, y, 153, 'Cute Icons: selected sticker and its delete control. Recorded earlier UI.')
    bottom2 = screenshot(SIGN, M + 180, y, 153, 'Signature: draw, erase, undo, redo and clear. Recorded earlier UI.')
    x = M + 354
    z = text('<b>PHOTO</b><br/>In the receipt editor’s Cute Icons tool, drag the photo within its frame and pinch to zoom. Touching an icon takes priority over the photo.', x, y, CW - 354, 10.1) + 18
    z = text('<b>ICONS</b><br/>Tap an icon to add it. Select it to move or resize it. Use its delete control to remove that selected icon.', x, z, CW - 354, 10.1) + 18
    z = text('<b>SIGNATURE</b><br/>Choose Signature and a pen color. Draw with one finger. Switch back to Cute Icons when you want to move a photo instead of drawing.', x, z, CW - 354, 10.1) + 18
    y = max(bottom1, bottom2, z) + 3
    note('Before you print', 'Keep faces inside the photo windows and keep signatures clear of important text. Zooming out can reveal white space. A retake starts a new capture sequence and clears the previous photo placement.', y)
    end()

def id_photo():
    y = page(13, 'CUSTOMER FLOW', 'ID Photo', 'Choose a layout, frame the face and verify the physical size.')
    y = steps([
        ('Start and choose ID Photo', 'Complete the enabled payment step. A voucher must be assigned to <b>ID Photo</b>.'),
        ('Capture or select a photo', 'Use the available camera flow. A gallery option is shown only when Admin enables it for ID Photo.'),
        ('Choose the ID layout', 'Select the offered <b>2 × 2 inch</b>, <b>1 × 1 inch</b> or <b>mixed</b> arrangement. Choose the required background and adjust face placement in the available controls.'),
        ('Check the face and sheet', 'Keep the face straight, eyes clear and head fully inside the intended crop. Confirm that the selected sheet size matches the paper loaded.'),
        ('Print one measured test', 'Measure the actual portrait with a ruler before offering the service. A 2-inch edge is <b>50.8 mm</b>; a 1-inch edge is <b>25.4 mm</b>.'),
    ], y)
    y = table(['Recommended start', 'Reason'], [
        ['Even lighting and a simple background', 'Helps keep face edges, skin tones and background adjustments consistent.'],
        ['Correct paper and matching media', 'Avoids unexpected scaling and excessive ink on the wrong paper.'],
        ['Balanced Photo; Epson X/Y at 0', 'Provides a stable baseline before quality or placement calibration.'],
    ], y, [215, CW - 215])
    note('Confirm the recipient’s requirements', 'PhotoTags layout dimensions do not establish acceptance for a passport, visa, school or government application. Check that recipient’s current photo, background, crop and expression requirements before producing the final sheet.', y, accent=TEAL)
    end()

def newspaper_designs():
    y = page(14, 'NEWSPAPER BOOTH', 'Four designs. One to four shots.', 'Current full-A4 template renders, shown with photo placeholders.')
    entries = [('The Daily Moment', 0, 3, '4-shot newspaper'), ('The PhotoTags Times', 1, 0, '1-shot front page'),
               ('Wanted', 2, 1, '2-shot wanted poster'), ('The Everyday Icon', 3, 2, '3-shot cover')]
    for i, (title, row, col, caption) in enumerate(entries):
        x = M + (i % 2) * (CW / 2 + 7); top = y + (i // 2) * 280
        text(escape(title), x, top, CW / 2 - 10, 11, NAVY, bold=True)
        tile(row, col, x + 28, top + 22, 175, 241)
        text(caption, x, top + 264, CW / 2 - 10, 8.6, MUTED)
    text('Every design supports 1, 2, 3 or 4 unique photos. Layouts reflow to use the A4 page; these are sample renders, not photographs of printed pages.', M, y + 570, CW, 9.3, MUTED)
    end()

def newspaper():
    y = page(15, 'CUSTOMER FLOW', 'Run Newspaper Booth on A4', 'Use an inkjet printer and A4 bond paper. Thermal printers are excluded.')
    y = steps([
        ('Enable and configure the mode', '<b>Admin &gt; Session &gt; Customer Mode Menu</b>: enable Newspaper Booth. Select it under Configure Mode. Choose the A4 printer and the starting design in Quick Setup.'),
        ('Choose a design and 1–4 frames', 'The starting design is an Admin preference. Customers can choose another offered design and frame count before capture.'),
        ('Pay when enabled', 'The separate <b>Newspaper Booth A4 print</b> price covers one page, regardless of shot count. The app default is <b>PHP 150.00</b>; set your own price. A newspaper voucher uses one print credit per page.'),
        ('Capture, sign and decorate', 'Follow all countdowns, adjust photos in their frames and add signatures or cute icons. Use the permitted retry when necessary.'),
        ('Print Newspaper and download', 'Print on the loaded A4 sheet. The app saves a local finished image and offers a download QR after a successful online upload. This mode does not make an animated GIF.'),
    ], y)
    y = table(['Fixed output', 'Value'], [
        ['Paper / orientation', 'A4, 210 × 297 mm / Portrait'],
        ['Media / quality', 'Plain paper / balanced quality'],
        ['Edges', 'Bordered output with safe margins; do not try to stretch to edge-to-edge A4.'],
        ['Pre-event check', 'Load the event paper and use <b>Print A4 Newspaper Test</b> in Admin &gt; Print.'],
    ], y, [160, CW - 160])
    note('Payment and upload readiness', 'Before accepting newspaper QR Ph payments, confirm with the PhotoTags account administrator that the newspaper payment service is enabled for the deployed website. Printing locally does not make an online payment or download available offline.', y, accent=TEAL)
    end()

def payments():
    y = page(16, 'PAYMENTS', 'Set prices before opening', 'Admin > Payments — payment method switches are shared; prices are separate.')
    y = table(['Payment choice', 'What the operator sets', 'What the guest does'], [
        ['Coins', 'Enable coin payments; configure/test PhotoTags-Coin in Admin &gt; Coin Reader.', 'Insert coins until the displayed amount is covered.'],
        ['Voucher', 'Enable vouchers; create or assign vouchers for one booth mode.', 'Scan the voucher QR or type its code for the matching booth mode.'],
        ['QR Ph', 'Pair the licensed device to the business; enable device QR Ph; refresh a configured Live merchant.', 'Scan the displayed payment QR using a supported wallet/bank app and wait for PhotoTags confirmation.'],
        ['Free sessions', 'Set the mode price to zero or disable payment methods, subject to app access rules.', 'Continue without a charge screen.'],
    ], y, [85, 220, CW - 305])
    y = para('<b>Where payment appears:</b> Photobooth and ID Photo pay before their capture flow. Receiptbooth normally selects its template/copies first; locked templates skip that selector. Newspaper selects design/shot count first, then payment.', y)
    y = note('Two different payments', '<b>License activation payment</b> enables app access. <b>Customer booth payment</b> pays the business for a session. Buying a license does not configure the business merchant or enable customer QR Ph automatically.', y)
    y = note('QR-only setup', 'If QR Ph is the only enabled method, the app goes straight to QR creation. Internet, business pairing and a fresh Live payment setup are required. A customer’s payment screenshot is not a substitute for confirmation in PhotoTags.', y, accent=TEAL)
    note('Payment or printing is uncertain', 'Do not issue repeated QRs or repeatedly start another paid session. Record the original payment reference and ask the account administrator to reconcile it. Leaving a QR screen does not cancel or refund a provider payment.', y, accent=PINK)
    end()

def vouchers():
    y = page(17, 'VOUCHERS', 'A voucher belongs to one mode', 'New in 0.2.109: enforce the mode for both scanning and typed codes.')
    y = steps([
        ('Create a mode-specific batch', '<b>Admin &gt; Payments &gt; Create Voucher Batch</b>. Tap <b>Choose booth mode (required)</b>. Select Photobooth, Receiptbooth, ID Photo or Newspaper Booth.'),
        ('Enter the batch details', 'Enter the event name, quantity (1–300), print credits per voucher and optional expiration in <b>YYYY-MM-DD</b> format. Tap Create. Creating a batch enables voucher acceptance.'),
        ('Check the label and print', 'Admin listings and newly printed slips show the mode. Print slips using a configured thermal printer, or skip printing. The random eight-character code remains the voucher identity.'),
        ('Assign old vouchers', 'Existing unassigned vouchers show <b>Mode not assigned</b>. Tap <b>Assign mode</b>, choose the booth and confirm. Codes, remaining credits, event and expiration are retained; old printed codes still work.'),
    ], y)
    y = table(['Example attempt', 'Result'], [
        ['Photobooth voucher → Photobooth', 'Accepted if valid, unexpired and sufficiently funded. One print credit is used.'],
        ['Photobooth voucher → Receiptbooth', '<b>Voucher is for Photobooth only</b>. No credits deducted; capture does not start.'],
        ['Unassigned old voucher → any mode', 'Blocked until Admin assigns a booth mode.'],
        ['Receiptbooth voucher → 3 physical copies', 'Requires and uses 3 credits. Newspaper uses 1 credit for 1 A4 page, whether it has 1 or 4 shots.'],
    ], y, [208, CW - 208])
    note('Local vouchers and cancellation', 'Vouchers belong to the issuing device’s local records. Protect those records: do not clear app data or uninstall as a troubleshooting step. Leaving a voucher-paid session can forfeit the credit already used; the app displays a warning.', y, accent=TEAL)
    end()

def downloads():
    y = page(18, 'AFTER PRINTING', 'Downloads, reprints and offline use', 'A download QR and a payment QR do different jobs.')
    y = table(['Feature', 'Connectivity / operator guidance'], [
        ['Capture and local printing', 'Can operate without an online photo upload while the app still grants licensed/trial access and local devices are available. Test the actual offline state before an event.'],
        ['Local vouchers / local coin reader', 'Local records and hardware are used. Do not promise offline service without checking app access and the complete booth setup.'],
        ['QR Ph customer payment', 'Requires internet, paired business and successful server/provider confirmation.'],
        ['Download QR', 'Requires an uploaded finished image and a reachable download service. Guests need connectivity to retrieve the file.'],
        ['License activation / online checks', 'Establish access online. This guide does not promise unlimited offline licensing.'],
        ['Business transaction reporting', 'Offline records stay queued for later synchronization when the app has eligible business/device pairing.'],
    ], y, [170, CW - 170])
    y = para('<b>Local finished files:</b> completed pages are saved under <b>Pictures/PhotoTags</b> using the app’s date-based folders. Keep enough device storage and retrieve a sample before the event.', y)
    y = para('<b>Saved-photo reprints:</b> use the saved-photo/gallery reprint control when enabled. Check the currently configured mode’s printer profile and paper before sending a copy. The current gallery flow does not collect payment automatically just because a reprint price is configured.', y)
    y = note('Read “sent” carefully', 'Dashboard reprint states describe data sent/requested and submitted, partial, failed or unknown outcomes. “Sent” does not independently confirm that paper physically came out. Check the printer before making another copy.', y)
    note('An upload failed?', 'An online upload failure does not by itself prevent a locally saved/printed newspaper or receipt. Retrieve the local copy and restore connectivity; never use the manual’s images as a live download QR.', y, accent=TEAL)
    end()

def troubleshoot():
    y = page(19, 'TROUBLESHOOTING', 'Check the simple cause first', 'Record the selected mode and printer before changing settings.')
    y = table(['Symptom', 'What to check / do next'], [
        ['Printer is missing', 'Power, cable/OTG, USB permission and exact model profile. For Bluetooth, pair in Android and select the printer in PhotoTags.'],
        ['L3210 print shifted or cropped', 'Use the current app; 4R paper for the photo/ID profile; X/Y offsets 0. Compare bordered/borderless tests. Check whether the template itself contains white space.'],
        ['High Photo takes too long / no page yet', 'Allow the larger job to finish. Check printer lights, paper and connection. Return to Balanced for the next controlled test only after the prior job is resolved.'],
        ['G80 photo too dark', 'Improve front lighting; start with Lighter photos, then compare Lightest. For generic USB names, confirm the G80-only photo setting.'],
        ['Thermal bands or incomplete receipt', 'Check stable power, correct profile and paper. Try Bluetooth Quality and compare the same image over USB. Confirm the physical page before reprinting.'],
        ['Wrong booth mode / no Newspaper choice', 'Check Admin &gt; Session &gt; Customer Mode Menu. Existing saved menus can keep new modes hidden after an upgrade.'],
        ['Voucher rejected', 'Check assigned mode, expiry, issuing device and credits. Old vouchers require Admin assignment. Wrong-mode attempts do not spend credits.'],
        ['QR payment unavailable or pending', 'Check internet, pairing, Live merchant readiness and Refresh payment setup. Keep the original reference; do not treat a wallet screenshot or display timeout as settlement.'],
        ['Paid license still pending', 'Return to Admin &gt; License and tap Check License with internet available. Keep the payment reference and device ID for support; avoid paying again to solve a pending state.'],
        ['Camera blank / download unavailable', 'Camera: source, permission and external USB connection. Download: internet, upload result and local saved copy.'],
    ], y, [165, CW - 165], 9.35, 8)
    note('When escalating', 'Send the app version, Android model, booth mode, exact printer/camera, connection type, paper, quality setting, time of the problem and relevant payment reference. Share customer photos only with permission.', y, accent=TEAL)
    end()

def checklist(number=20):
    y = page(number, 'PRINT THIS PAGE', 'Event opening checklist', 'Initial each check after testing the real event setup.')
    checks = [
        'App version and license access confirmed; Admin PIN changed.',
        'Printer powered, correct paper loaded, spare paper/ink available.',
        'Camera source, eye-level position, front lighting and framing checked.',
        '5-second timer and one retry confirmed, or your tested alternatives.',
        'Every visible booth mode has its own correct printer/output profile.',
        'A full customer session physically printed in every enabled mode.',
        'ID portraits measured; A4 newspaper border and bottom text checked.',
        'Prices confirmed; each enabled payment method tested appropriately.',
        'Old vouchers assigned; wrong-mode voucher rejected without a debit.',
        'Download link opened on a guest phone, or offline procedure explained.',
        'Storage space checked; local finished image located; app restart tested.',
        'Pending payments/uncertain print jobs resolved before serving guests.',
    ]
    for item in checks:
        c.setStrokeColor(MUTED); c.rect(M, H - y - 11, 10, 10, fill=0, stroke=1)
        bottom = text(escape(item), M + 23, y - 2, CW - 23, 10.1)
        y = max(y + 31, bottom + 12)
    y += 7
    label('MY TESTED SETTINGS', M, y); y += 25
    for field in ['Event / operator / date', 'Android device / camera', 'Printer(s) / USB or Bluetooth',
                  'Paper / quality / G80 lightness', 'Photobooth / Receipt / ID / Newspaper prices', 'Support contact / notes']:
        text(escape(field), M, y, 243, 9.3, MUTED)
        c.setStrokeColor(LINE); c.line(M + 247, H - y - 14, W - M, H - y - 14)
        y += 32
    end()

def references():
    y = page(21, 'SUPPORT & SOURCES', 'Keep this guide with the booth', 'Version-scoped guidance, with visual and hardware references.')
    y = para('This guide was checked against PhotoTags Android <b>0.2.109 (120)</b> and its current setup, payment, voucher and printer controls. Factory defaults and menu paths refer to that app version. Suggested event settings are operator starting points, not hardware calibration results.', y)
    y = note('Screenshots and illustrations', 'Pages 1, 17 and 18 use the owner-supplied receipt recording, with a fictional generated portrait composited into the screens; earlier UI may differ. Pages 1 and 20 use full-A4 template renders with photo placeholders. Pages 7, 9 and 11 are labelled illustrations based on current Admin controls. Page 9 includes the app’s bundled Floral Garden artwork with drawn frame annotations. Connection maps are illustrations.', y, accent=TEAL)
    y = para('<b>Hardware references</b> — consulted 25 November 2026. Manufacturer capabilities do not by themselves establish support in PhotoTags’ Android direct-print profiles.', y)
    refs = [
        ('[1] Epson Philippines — EcoTank L3210', 'https://www.epson.com.ph/For-Home/Printers/Home-Office-Printers/Epson-EcoTank-L3210-A4-All-in-One-Ink-Tank-Printer/p/C11CJ68501', 'Borderless photo support is limited to 4R; larger sheets retain margins.'),
        ('[2] Epson Philippines — EcoTank L121', 'https://www.epson.com.ph/For-Home/Printers/Ink-Tank/Ink-Tank-System/Epson-EcoTank-L121-A4-Ink-Tank-Printer/p/C11CD76503', 'The listed paper sizes are A4, Letter and Legal, with 3 mm print margins.'),
        ('[3] Canon Philippines — PIXMA G1010 specifications', 'https://ph.canon/en/consumer/pixma-g1010/main/specification', 'Paper/media compatibility and manufacturer borderless sizes. PhotoTags still applies its own layout geometry.'),
    ]
    for title, url, body in refs:
        y = para(f'<link href="{url}" color="#315BFF"><b>{escape(title)}</b></link><br/>{escape(body)}', y, 10.1)
    y = note('Getting help', 'Use your PhotoTags account administrator or the support contact supplied with your license. The public product/download site is <link href="https://www.phototags.app" color="#315BFF">www.phototags.app</link>. Have the app version, device ID and relevant transaction reference ready; do not send passwords, Admin PINs or merchant API secrets.', y)
    text('No new physical printer or camera acceptance test was performed to produce this manual. Complete the checklist on page 26 using the exact equipment and paper at your event.', M, y, CW, 9.7, MUTED)
    end()

def new_canvas(path):
    result = canvas.Canvas(str(path), pagesize=A4, pageCompression=1)
    result.setTitle('PhotoTags User Manual and Recommended Settings — Android 0.2.109')
    result.setAuthor('PhotoTags')
    result.setSubject('Branding, Admin templates, booth setup, printer settings, payments, vouchers and event checklist')
    return result

if __name__ == '__main__':
    main_path = OUT / 'PhotoTags_User_Manual_0.2.109_Expanded.pdf'
    c = new_canvas(main_path)
    c.setTitle('PhotoTags Expanded User Manual — Branding, Admin Templates and Recommended Settings')
    for draw in [cover, contents, first_setup, equipment, admin,
                 branding_setup, branding_visual, photobooth_admin, photobooth_editor,
                 receipt_admin, receipt_editor, settings, camera, inkjet, thermal,
                 photobooth, receipt, decorating, id_photo, newspaper_designs, newspaper, payments,
                 vouchers, downloads, troubleshoot, checklist, references]:
        draw()
    c.save()
    shutil.copyfile(main_path, OUT / 'PhotoTags_User_Manual_0.2.109.pdf')
    TOTAL = 2
    c = new_canvas(OUT / 'PhotoTags_Settings_Quick_Reference_0.2.109.pdf')
    c.setTitle('PhotoTags Settings Quick Reference and Event Checklist — Android 0.2.109')
    settings(1); checklist(2); c.save()
    (OUT / 'layout-audit.json').write_text(json.dumps(AUDIT, indent=2), encoding='utf-8')
    print(main_path)
    print('Expanded manual: 27 A4 pages. Quick reference: 2 A4 pages.')
