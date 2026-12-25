#!/usr/bin/env python3
"""Usa la app por fuera, como lo haría una persona: toca, desliza y revisa lo que se ve.
Uso: e2e.py <apk> <carpeta de capturas>. Necesita un emulador o teléfono conectado por adb."""
import json, os, re, subprocess, sys, time, urllib.request, xml.etree.ElementTree as ET

PKG = 'mx.com.informadorweb.mxnews'
APK, SALIDA = sys.argv[1], sys.argv[2]
os.makedirs(SALIDA, exist_ok=True)
resultados = []


def adb(*a, ok=True, t=60):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=t)
    if ok and r.returncode:
        raise RuntimeError(f'adb {a}: {r.stderr.decode()[:400]} {r.stdout.decode()[:400]}')
    return r.stdout


def sh(c, **k):
    return adb('shell', c, **k).decode(errors='replace').strip()


SDK = int(sh('getprop ro.build.version.sdk'))
ANCHO, ALTO = map(int, re.findall(r'(\d+)x(\d+)', sh('wm size'))[-1])


class Nodo:
    def __init__(self, e):
        self.texto, self.desc, self.pkg, self.id = e.get('text', ''), e.get('content-desc', ''), e.get('package', ''), e.get('resource-id', '')
        self.x1, self.y1, self.x2, self.y2 = map(int, re.findall(r'-?\d+', e.get('bounds', '[0,0][0,0]')))
        self.cx, self.cy = (self.x1 + self.x2) // 2, (self.y1 + self.y2) // 2

    def visible(self):
        return self.x2 > self.x1 and self.y2 > self.y1 and 0 <= self.cx < ANCHO and 0 <= self.cy < ALTO


def nodos():
    for _ in range(6):
        s = adb('exec-out', 'uiautomator dump /dev/tty', ok=False).decode(errors='replace')
        i, j = s.find('<?xml'), s.rfind('</hierarchy>')
        if i >= 0 and j > 0:
            return [n for n in map(Nodo, ET.fromstring(s[i:j + 12]).iter('node')) if n.visible()]
        time.sleep(.7)
    return []


def buscar(patron, pkg=None, lista=None, fuera=False):
    r = re.compile(patron, re.I)
    for n in (nodos() if lista is None else lista):
        if (r.search(n.texto) or r.search(n.desc)) and (pkg is None or n.pkg == pkg) and not (fuera and n.pkg == PKG):
            return n


def esperar(patron, t=25, pkg=None, fuera=False):
    fin = time.time() + t
    while True:
        n = buscar(patron, pkg, fuera=fuera)
        if n:
            return n
        if time.time() > fin:
            vistos = [x.texto or x.desc for x in nodos() if x.texto or x.desc][:45]
            raise AssertionError(f'no apareció /{patron}/. En pantalla: {vistos}')
        time.sleep(.5)


def tocar(n):
    sh(f'input tap {n.cx} {n.cy}'); time.sleep(1.1)


# Con menos de medio segundo, un emulador lento pierde el movimiento y lo entrega como un toque.
def deslizar(x1, y1, x2, y2, ms=650):
    sh(f'input swipe {int(x1)} {int(y1)} {int(x2)} {int(y2)} {ms}'); time.sleep(1.2)


def tecla(k):
    sh(f'input keyevent {k}'); time.sleep(1.3)


def foto(nombre):
    with open(f'{SALIDA}/{nombre}.png', 'wb') as f:
        f.write(adb('exec-out', 'screencap', '-p'))


def al_frente():
    return sh("dumpsys activity activities | grep -E 'ResumedActivity' | head -1")


def errores():
    s = adb('logcat', '-d', '-b', 'crash', ok=False).decode(errors='replace')
    # También cuenta "la app no responde": si pasa en la pantalla de inicio, Android olvida que estaba elegida.
    n = adb('logcat', '-d', '-b', 'events', ok=False).decode(errors='replace')
    return [b for b in s.split('FATAL EXCEPTION') if PKG in b] + [l for l in n.splitlines() if 'am_anr' in l and PKG in l]


def paso(nombre):
    def deco(f):
        t = time.time()
        try:
            f(); err = None
        except Exception as e:  # se anota y se sigue, para ver todo lo que falla en una sola corrida
            err = f'{type(e).__name__}: {e}'
            with open(f'{SALIDA}/FALLA-{len(resultados):02d}-logcat.txt', 'wb') as g: g.write(adb('logcat', '-d', '-t', '3000', ok=False))
            foto('FALLA-' + re.sub(r'\W+', '-', nombre)[:50])
        resultados.append((nombre, err))
        print(('✓' if err is None else '✗'), nombre, f'({time.time() - t:.0f}s)', (err or '')[:700], flush=True)
        return f
    return deco


def permiso():
    n = buscar('^crear$|^create$|^permitir$|^allow$')
    if n: tocar(n)
    time.sleep(1.5)


def widget_vivo():
    fin = time.time() + 45
    while time.time() < fin:
        l = nodos()
        if buscar('^EN VIVO$', lista=l) and buscar(una_nota, lista=l): return
        time.sleep(1.5)
    raise AssertionError('el widget no mostró noticias: ' + str([x.texto for x in nodos() if x.texto]))


IZQ, DER, MED = ANCHO * .12, ANCHO * .9, ALTO * .5
a_noticias = lambda: deslizar(IZQ + ANCHO * .1, ALTO * .42, DER, ALTO * .42)


def feed():
    for i in range(8):
        try:
            return json.load(urllib.request.urlopen('https://api.xinews.informadorweb.com.mx/v1/feed?limit=24', timeout=12))['items']
        except Exception as e:
            print('la API no respondió, se reintenta:', e, flush=True); time.sleep(6)
    sys.exit('la API de noticias no responde desde este equipo')


titulos = [i['titulo'] for i in feed() if i['tipo'] == 'noticia']
primera = re.escape(titulos[0][:28])
una_nota = '|'.join(re.escape(t[:24]) for t in titulos)
previo = sh("cmd shortcut get-default-launcher 2>/dev/null | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+' | head -1")
print('Android', SDK, f'{ANCHO}x{ALTO}', 'inicio de fábrica:', previo, flush=True)
adb('logcat', '-c', ok=False)


version = lambda: int(re.search(r'versionCode=(\d+)', sh(f'dumpsys package {PKG}')).group(1))


@paso('se instala')
def _():
    adb('install', '-r', '-g', APK, t=120)
    sh('settings put global mxnews_sin_metricas 1')


@paso('se actualiza sobre la versión anterior')
def _():
    import glob
    viejas = sorted(glob.glob(os.path.join(os.path.dirname(os.path.abspath(__file__)), '../entrega/anteriores/*.apk')))
    if not viejas: return
    adb('uninstall', PKG, ok=False); adb('install', viejas[-1], t=180); v = version(); adb('install', '-r', APK, t=180)
    print('  ', v, '→', version(), flush=True); assert version() >= v


@paso('el portal abre con noticias en vivo')
def _():
    sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    esperar('Activa la pantalla menos uno', 60 if SDK >= 30 else 240); esperar(una_nota, 40); time.sleep(3); foto('01-portal')


@paso('se activa como pantalla de inicio desde la app')
def _():
    tocar(esperar('^Activar$', pkg=PKG)); time.sleep(1.5)
    if SDK >= 29:
        foto('02-permiso-inicio')
        for intento in range(3):
            try:
                tocar(esperar('^MX News( Inicio)?$', 12, fuera=True)); foto('02b-elegido')
                tocar(esperar('^(hacer|establecer|usar).*predeterminad[ao]$|^set as default$|^aceptar$|^ok$', 12, fuera=True)); break
            except AssertionError:
                # Recién encendido, Android actualiza su módulo de permisos y con eso cierra el cuadro del sistema
                # (am_kill "change com.google.android.permissioncontroller"). Se vuelve a pedir como lo haría una persona.
                a = buscar('^Activar$', pkg=PKG)
                if intento == 2 or not a: raise
                print('  aviso: el sistema cerró su cuadro y se volvió a pedir', flush=True); tocar(a); time.sleep(1.5)
    else:
        foto('02-permiso-inicio')
        tocar(esperar('^MX News Inicio$', fuera=True)); n = buscar('^siempre$', fuera=True)
        if n: tocar(n)
    esperar('Abrir MX News', 60, PKG)  # la app lleva sola al escritorio nuevo, sin tocar nada más
    assert 'HomeActivity' in al_frente(), al_frente()
    time.sleep(3); foto('03-inicio')


if 'HomeActivity' not in al_frente():  # para que un fallo aquí no tape lo que sigue
    tecla('KEYCODE_BACK'); sh(f'cmd package set-home-activity {PKG}/.lanzador.HomeActivity', ok=False); tecla('KEYCODE_HOME')


@paso('deslizar a la derecha abre la pantalla menos uno')
def _():
    a_noticias()
    esperar('^Buen[oa]s', pkg=PKG); esperar(primera, 30, PKG); time.sleep(2.5); foto('04-menos-uno')
    assert not buscar('Abrir MX News'), 'el escritorio sigue a la vista'


@paso('los anuncios conservan "Ejemplo de pauta"')
def _():
    for _ in range(14):
        if buscar('PATROCINADO · EJEMPLO DE PAUTA'): break
        deslizar(MED * .5, ALTO * .75, MED * .5, ALTO * .4)
    esperar('PATROCINADO · EJEMPLO DE PAUTA', 3); time.sleep(1.5); foto('05-menos-uno-anuncio')


@paso('una nota se abre y Volver regresa a la menos uno')
def _():
    n = next((x for x in nodos() if re.search(una_nota, x.texto) and ALTO * .1 < x.cy < ALTO * .9), None)
    if not n:
        deslizar(ANCHO / 2, ALTO * .4, ANCHO / 2, ALTO * .75); n = esperar(una_nota, 5)
    tocar(n); esperar('Volver'); esperar('Xinhua ·', 20); time.sleep(2.5); foto('06-nota')
    for _ in range(14):
        if buscar('Compartir en WhatsApp'): break
        deslizar(ANCHO / 2, ALTO * .8, ANCHO / 2, ALTO * .22, 500)
    esperar('Compartir en WhatsApp', 3); foto('07-nota-final')
    tecla('KEYCODE_BACK')
    assert 'HomeActivity' in al_frente(), al_frente()
    assert not buscar('Abrir MX News'), 'debía regresar a las noticias, no al escritorio'


@paso('el botón de inicio regresa al escritorio')
def _():
    tecla('KEYCODE_HOME'); esperar('Abrir MX News', 5)


@paso('atrás no saca de la pantalla de inicio')
def _():
    tecla('KEYCODE_BACK'); esperar('Abrir MX News', 5); assert 'HomeActivity' in al_frente()


@paso('deslizar hacia arriba muestra las apps, se busca y se abre una')
def _():
    deslizar(ANCHO / 2, ALTO * .62, ANCHO / 2, ALTO * .2)
    campo = esperar('Buscar apps', 5, PKG); time.sleep(1); foto('08-apps')
    tocar(campo); sh('input text ' + ('config' if sh('getprop persist.sys.locale').startswith('es') else 'settings')); time.sleep(1.5)
    if SDK < 30:  # el cursor que parpadea impide leer la pantalla en Android 9: se abre con la tecla Ir
        tecla('KEYCODE_ENTER')
    else:
        for _ in range(8):
            l = nodos(); n = [x for x in l if re.fullmatch('ajustes|configuraci[oó]n|settings', x.texto, re.I) and x.pkg == PKG and x.cy > campo.y2]
            if n and not buscar('^Chrome$', lista=l): break
            time.sleep(1)
        assert n, 'no encontró Ajustes'
        tocar(n[0])
    time.sleep(1.5); assert 'settings' in al_frente().lower(), al_frente()
    tecla('KEYCODE_HOME'); esperar('Abrir MX News', 5); assert not buscar('Buscar apps')


@paso('la app agrega su widget 4×2 a esta pantalla de inicio')
def _():
    sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); tocar(esperar('Más opciones')); tocar(esperar('Agregar widget 4×2'))
    esperar('¿Agregar a la pantalla de inicio'); time.sleep(1); foto('09-agregar-widget'); tocar(esperar('^Agregar$')); permiso()
    tecla('KEYCODE_HOME'); widget_vivo(); time.sleep(4); foto('10-widget-4x2')


@paso('el selector de widgets agrega el 4×4')
def _():
    deslizar(ANCHO / 2, ALTO * .6, ANCHO / 2, ALTO * .6, 900)
    esperar('^Listo$', 5); foto('11-editar'); tocar(esperar('^Widgets$')); time.sleep(2); foto('12-selector')
    tocar(esperar('MX News 4×4')); permiso(); time.sleep(3); esperar('ÚLTIMA HORA', 45); esperar(una_nota, 20); time.sleep(3); foto('13-widget-4x4')


@paso('tocar una noticia del widget abre la nota')
def _():
    l = nodos(); u = buscar('ÚLTIMA HORA', lista=l); assert u
    n = next(x for x in l if re.search(una_nota, x.texto) and x.cy > u.y2 + 20)
    tocar(n); esperar('Volver', 15); tecla('KEYCODE_BACK'); assert 'HomeActivity' in al_frente(), al_frente()


@paso('el escritorio se conserva al reiniciar la app')
def _():
    sh(f'am force-stop {PKG}'); tecla('KEYCODE_HOME'); esperar('Abrir MX News'); widget_vivo()


@paso('mover y quitar en el modo de edición')
def _():
    antes = buscar('^EN VIVO$'); assert antes
    deslizar(ANCHO / 2, ALTO * .5, ANCHO / 2, ALTO * .5, 900); esperar('^Listo$', 5)
    n = esperar('^Mover MX News 4×2'); deslizar(n.cx, n.cy, n.cx, n.cy + ALTO * .13, 700); time.sleep(1); foto('14-movido')
    d = esperar('^Mover MX News 4×2'); assert d.cy > n.cy + 40, f'no se movió: {n.cy} → {d.cy}'
    tocar(esperar('^Quitar reloj')); time.sleep(1); assert not buscar('^Quitar reloj'), 'el reloj sigue'
    tocar(esperar('^Listo$')); esperar('Abrir MX News', 5)


@paso('sin internet muestra lo último guardado')
def _():
    sh('svc wifi disable; svc data disable'); time.sleep(4); sh(f'am force-stop {PKG}'); tecla('KEYCODE_HOME'); esperar('Abrir MX News'); a_noticias()
    try:
        esperar('Sin conexión', 40); esperar(una_nota, 5); foto('15-sin-conexion')
    finally:
        sh('svc wifi enable; svc data enable'); tecla('KEYCODE_HOME')
        for _ in range(45):
            if 'VALIDATED' in sh("dumpsys connectivity | grep -E 'NetworkAgentInfo.*CONNECTED' | grep -v 'not validated' | head -3", ok=False): break
            time.sleep(2)


def red_colgada(si):
    """La red parece conectada pero nada contesta, como con mala señal."""
    for t in ('iptables', 'ip6tables'):
        for puerto in (443, 80): sh(f'{t} -w {"-I" if si else "-D"} OUTPUT -p tcp --dport {puerto} -j DROP', ok=False)


@paso('con mala señal, tocar el widget no cierra la app')
def _():
    red_colgada(True)
    try:
        sh(f'am force-stop {PKG}'); tecla('KEYCODE_HOME'); time.sleep(3)
        for _ in range(2):
            sh(f'am broadcast -f 0x10000000 -n {PKG}/.widget.Widget44 -a {PKG}.REFRESCAR', ok=False); time.sleep(14)
        assert not errores(), errores()[0][:600]
        tecla('KEYCODE_HOME'); assert 'HomeActivity' in al_frente(), 'dejó de ser la pantalla de inicio: ' + al_frente()
    finally: red_colgada(False)


@paso('el menú se cierra al salir de la app')
def _():
    abrir = lambda: sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1')
    abrir(); tocar(esperar('Más opciones', pkg=PKG)); esperar('Agregar widget 4×2'); tecla('KEYCODE_HOME'); time.sleep(1); abrir(); time.sleep(2.5)
    esperar('Más opciones', pkg=PKG)  # con el menú abierto encima, la app de abajo no se alcanza a leer
    assert not buscar('Agregar widget 4×2'), 'el menú siguió abierto'
    tecla('KEYCODE_HOME')


@paso('el botón de inicio regresa aunque haya un dedo en la pantalla')
def _():
    if SDK < 30: return  # antes de Android 11 no hay forma de dejar un dedo apoyado desde fuera
    y = int(ALTO * .72); dedo = lambda a, x: sh(f'input motionevent {a} {int(ANCHO * x)} {y}')
    tecla('KEYCODE_HOME'); lugar = esperar('^Maps$', pkg=PKG).cx  # un ícono de la página principal
    deslizar(DER, y, IZQ, y, 300)
    dedo('DOWN', .5); dedo('MOVE', .46); dedo('MOVE', .4); dedo('MOVE', .45)
    try:
        tecla('KEYCODE_HOME'); time.sleep(1); n = buscar('^Maps$', pkg=PKG)
        assert n and abs(n.cx - lugar) < 4, 'no terminó en la página principal'
    finally: dedo('UP', .45); time.sleep(1); tecla('KEYCODE_HOME')


@paso('aguanta 600 toques al azar')
def _():
    sh(f'monkey -p {PKG} --throttle 35 --pct-syskeys 0 --pct-appswitch 0 -s 42 600', ok=False, t=120); tecla('KEYCODE_HOME'); tecla('KEYCODE_HOME'); esperar('Abrir MX News', 15)


@paso('se ve bien en un teléfono chico y en modo oscuro')
def _():
    global ANCHO, ALTO
    grande = (ANCHO, ALTO)
    if SDK >= 29: sh('cmd uimode night yes', ok=False)
    sh('wm size 720x1440; wm density 320'); ANCHO, ALTO = 720, 1440; time.sleep(5)
    try:
        tecla('KEYCODE_HOME'); esperar('Abrir MX News', 20); time.sleep(3); foto('18-chico-inicio')
        l = nodos(); d = buscar('^Teléfono$', lista=l)
        assert d and d.y2 <= ALTO, 'el dock se sale de la pantalla'
        deslizar(ANCHO * .22, ALTO * .5, ANCHO * .9, ALTO * .5); esperar('^Buen[oa]s|Xinhua ·', 15, PKG)
        assert not buscar('Abrir MX News'), 'no abrió la menos uno'  # conserva la altura donde se quedó la lectura
        time.sleep(2); foto('19-chico-menos-uno')
    finally:
        sh('wm size reset; wm density reset'); ANCHO, ALTO = grande
        if SDK >= 29: sh('cmd uimode night no', ok=False)
        time.sleep(5); tecla('KEYCODE_HOME')


@paso('en la pantalla de inicio de fábrica funcionan los widgets')
def _():
    assert previo, 'no se detectó el inicio de fábrica'
    sh(f'cmd package set-home-activity {previo}'); time.sleep(1); tecla('KEYCODE_HOME'); assert PKG not in al_frente(), al_frente()
    sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); time.sleep(3)
    for _ in range(4):
        l = nodos()
        if buscar('Más opciones', lista=l) and not buscar('Agregar widget', lista=l): break
        tecla('KEYCODE_BACK'); sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); time.sleep(2)
    for intento in range(2):
        tocar(esperar('Más opciones'))
        try: tocar(esperar('Agregar widget 4×2', 10)); break
        except AssertionError:
            # El paso anterior cambia tamaño y modo oscuro; si el sistema lo aplica tarde, la pantalla se rehace y el menú se cierra.
            if intento: raise
            print('  aviso: el menú se cerró y se volvió a abrir', flush=True)
    time.sleep(1.5); foto('16-fabrica-permiso')
    esperar('agregar|añadir|^add', 10, fuera=True)
    tocar(max((n for n in nodos() if n.pkg != PKG and re.search('agregar|añadir|^add', n.texto, re.I)), key=lambda n: n.cy)); time.sleep(2); tecla('KEYCODE_HOME')
    for _ in range(3):
        if buscar('^EN VIVO$'): break
        deslizar(DER, MED, IZQ, MED)
    widget_vivo(); time.sleep(3); foto('17-widget-en-fabrica')


@paso('sin cierres inesperados')
def _():
    e = errores(); assert not e, '\n'.join(x[:1500] for x in e)


malos = [n for n, e in resultados if e]
print(f'\nAndroid {SDK}: {len(resultados) - len(malos)} de {len(resultados)} pruebas bien')
with open(f'{SALIDA}/resultado.txt', 'w') as f:
    f.write(f'Android {SDK}\n' + '\n'.join(('OK    ' if not e else 'FALLA ') + n + (f' | {e}' if e else '') for n, e in resultados) + '\n')
sys.exit(1 if malos else 0)
