#!/usr/bin/env python3
"""Repite muchas veces lo que falló de forma intermitente. uso: repetir.py <apk> <salida>"""
import os, random, sys
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'e2e.py')).read().split('\ndef paso(')[0])
cuenta = {}
DIA = '^(lunes|martes|miércoles|jueves|viernes|sábado|domingo),'


def anota(prueba, bien, detalle=''):
    cuenta.setdefault(prueba, []).append(bien)
    if not bien: foto(f'{prueba}-{len(cuenta[prueba])}')
    print('bien ' if bien else 'FALLA', prueba, len(cuenta[prueba]), detalle, flush=True)


def inicio():
    sh('input keyevent KEYCODE_HOME'); time.sleep(2.2)


def cuadros(seg=3):
    """Cuadros que dibuja la app en unos segundos sin tocar nada: si nunca descansa, gasta batería."""
    sh(f'dumpsys gfxinfo {PKG} reset'); time.sleep(seg)
    m = re.findall(r'Total frames rendered: (\d+)', sh(f'dumpsys gfxinfo {PKG}'))
    return m


def en_principal():
    n = buscar(DIA, pkg=PKG)
    return (n is not None and abs(n.x1 - reloj_x) < 4), (f'reloj en x={n.x1}, debe ser {reloj_x}' if n else 'el reloj no se ve') + f' | cuadros {cuadros()}'


adb('install', '-r', APK, t=180); sh('settings put global mxnews_sin_metricas 1')
sh(f'cmd package set-home-activity {PKG}/.lanzador.HomeActivity'); inicio(); time.sleep(6)
deslizar(ANCHO / 2, ALTO * .6, ANCHO / 2, ALTO * .6, 900); tocar(esperar('^Widgets$')); time.sleep(2); tocar(esperar('MX News 4×4'))
time.sleep(1); n = buscar('^crear$|^create$|^permitir$|^allow$'); n and tocar(n)
time.sleep(5); inicio(); reloj_x = esperar(DIA, pkg=PKG).x1; print('reloj en', reloj_x, 'cuadros', cuadros(), flush=True)

pagina2 = lambda: deslizar(ANCHO * .9, ALTO * .72, ANCHO * .1, ALTO * .72, 300)
# 1. Botón de inicio tocado dos veces seguidas desde la segunda página, con distintas pausas.
for i in range(24):
    pagina2(); p = (i % 8) * .06
    sh(f'input keyevent KEYCODE_HOME; sleep {p:.2f}; input keyevent KEYCODE_HOME'); time.sleep(2.2)
    anota('doble-inicio', *en_principal())
# 2. Con teclado o flechas (sin modo táctil) y regresando de otra app.
for i in range(8):
    pagina2(); sh('input keyevent KEYCODE_DPAD_DOWN; input keyevent KEYCODE_DPAD_DOWN'); inicio(); anota('inicio-tras-flechas', *en_principal())
for i in range(6):
    pagina2(); sh('input keyevent KEYCODE_DPAD_DOWN'); sh('am start -a android.settings.SETTINGS'); time.sleep(2); inicio(); inicio(); anota('inicio-tras-otra-app', *en_principal())
# 3. El menú no sigue abierto al volver a la app.
for i in range(8):
    sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); tocar(esperar('Más opciones', pkg=PKG)); vio = buscar('Agregar widget 4×2') is not None
    inicio(); sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); time.sleep(2.5)
    w = sh("dumpsys window windows | grep -E 'Window #' | grep -ciE 'emergente|popup|pop-up'")
    anota('menu-al-volver', vio and w == '0', f'se abrió={vio}, ventanas de menú al volver={w}'); tecla('KEYCODE_BACK')
# 4. Toques al azar y luego inicio dos veces.
for i in range(10):
    inicio(); sh(f'monkey -p {PKG} --throttle 35 --pct-syskeys 0 --pct-appswitch 0 -s {42 if i < 3 else random.randint(1, 9999)} 600', ok=False, t=150)
    inicio(); inicio(); anota('azar-e-inicio', *en_principal())
    if not buscar(DIA, pkg=PKG):
        sh('input keyevent KEYCODE_BACK'); inicio()
    if not buscar('Abrir MX News', pkg=PKG): break

print('RESUMEN', 'Android', SDK, os.path.basename(APK), {p: f'{sum(r)} de {len(r)}' for p, r in cuenta.items()}, 'cierres:', len(errores()), flush=True)
sys.exit(0 if all(all(r) for r in cuenta.values()) else 1)
