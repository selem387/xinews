#!/usr/bin/env python3
"""Repite muchas veces el cuadro de activación y el menú, y anota qué los cierra. uso: repetir.py <apk> <salida>"""
import os, sys
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'e2e.py')).read().split('\ndef paso(')[0])

registro = open(f'{SALIDA}/eventos.txt', 'wb')
adb('logcat', '-c', ok=False)
subprocess.Popen(['adb', 'logcat', '-b', 'events,main,system,crash', '-v', 'time'], stdout=registro)
reloj = lambda: sh("date '+%m-%d %H:%M:%S'").strip()
ventana = lambda: sh("dumpsys window | grep -E 'mCurrentFocus'").strip()
frente = lambda: sh("dumpsys activity activities | grep -E 'ResumedActivity' | head -1").strip()
hay_menu = lambda: buscar('^Agregar widget 4×2$', pkg=PKG) is not None
popup = lambda: any(x in ventana() for x in ('Ventana emergente', 'PopupWindow', 'Pop-Up', 'Popup'))
hay_cuadro = lambda: 'RequestRole' in frente()
cuenta = {}

def anota(prueba, i, bien, detalle=''):
    cuenta.setdefault(prueba, []).append(bien)
    if not bien:
        foto(f'{prueba}-{i}')
    print(('bien ' if bien else 'FALLA'), prueba, i, reloj(), detalle, flush=True)

def vigila(hay, segundos, con_lector):
    """Primero espera a que aparezca (4 s), luego mira si se queda abierto."""
    t = time.time(); vio = False
    while time.time() < t + 4 and not vio: vio = hay()
    if not vio: return False, 'no apareció | ' + ventana()
    t = time.time()
    while time.time() < t + segundos:
        if con_lector: nodos()
        if not hay(): return False, f'se cerró solo a los {time.time() - t:.1f}s (lector={con_lector}) | {ventana()}'
        time.sleep(.3)
    return True, f'lector={con_lector}'

def abre():
    sh(f'monkey -p {PKG} -c android.intent.category.LAUNCHER 1'); time.sleep(3)

adb('install', '-r', APK, t=180); sh('settings put global mxnews_sin_metricas 1')
abre(); time.sleep(8)

# 2. Menú, sin cambiar nada.
def menu(prueba, i):
    n = buscar('Más opciones', pkg=PKG)
    if not n: abre(); n = esperar('Más opciones', pkg=PKG)
    antes = ventana(); tocar(n); vista = [ventana()]
    bien, d = vigila(popup, 6, i % 2 == 0); vista.append(ventana())
    if bien and not hay_menu(): bien, d = False, 'hay ventana pero sin renglones'
    anota(prueba, i, bien, f'toque {n.cx},{n.cy} | {d}' + ('' if bien else f' | antes {antes} | después {vista}'))
    if popup(): tecla('KEYCODE_BACK')
for i in range(20): menu('menu', i)

fabrica = sh("cmd shortcut get-default-launcher 2>/dev/null | grep -oE '[a-zA-Z0-9_.]+/[a-zA-Z0-9_.]+' | head -1")
grande = (ANCHO, ALTO)
for i in range(20):  # la misma secuencia de la prueba que falló
    sh(f'cmd package set-home-activity {PKG}/.lanzador.HomeActivity'); tecla('KEYCODE_HOME')
    sh('cmd uimode night yes; wm size 720x1440; wm density 320'); time.sleep(5); tecla('KEYCODE_HOME'); time.sleep(3)
    sh('wm size reset; wm density reset; cmd uimode night no'); time.sleep(5); tecla('KEYCODE_HOME')
    sh(f'cmd package set-home-activity {fabrica}'); time.sleep(1); tecla('KEYCODE_HOME'); abre()
    menu('menu-tras-cambio', i)

for p, r in cuenta.items(): print(f'RESUMEN Android {SDK} {p}: {sum(r)} de {len(r)}', flush=True)
e = errores(); print('RESUMEN cierres de la app:', len(e), flush=True)
