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
hay_menu = lambda: 'PopupWindow' in sh("dumpsys window windows | grep -E 'Window #'") or 'Pop-Up' in sh("dumpsys window windows | grep -E 'Window #'")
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

# 1. Cuadro de activación: la primera vuelta es recién encendido, como en la prueba que falló.
for i in range(14):
    n = buscar('^Activar$', pkg=PKG)
    if not n:
        tecla('KEYCODE_BACK') if hay_cuadro() else None; abre(); n = esperar('^Activar$', pkg=PKG)
    tocar(n)
    bien, d = vigila(hay_cuadro, 2, False)
    if bien:
        o = buscar('^MX News( Inicio)?$', fuera=True)
        if o: tocar(o)
        bien, d = vigila(hay_cuadro, 12, i % 2 == 0)
        d += '' if o else ' | sin renglón de MX News'
    anota('cuadro', i, bien, d)
    for _ in range(3):
        if not hay_cuadro(): break
        tecla('KEYCODE_BACK')

# 2. Menú, sin cambiar nada.
def menu(prueba, i):
    n = buscar('Más opciones', pkg=PKG)
    if not n: abre(); n = esperar('Más opciones', pkg=PKG)
    tocar(n); bien, d = vigila(hay_menu, 6, i % 2 == 0); anota(prueba, i, bien, f'toque {n.cx},{n.cy} | ' + d)
    if hay_menu(): tecla('KEYCODE_BACK')
for i in range(20): menu('menu', i)

# 3. Menú después de cambiar tamaño y modo oscuro, como en la prueba que falló.
grande = (ANCHO, ALTO)
for i in range(10):
    sh('cmd uimode night yes; wm size 720x1440; wm density 320'); time.sleep(5); tecla('KEYCODE_HOME')
    sh('wm size reset; wm density reset; cmd uimode night no'); time.sleep(5); tecla('KEYCODE_HOME'); time.sleep(1); abre()
    menu('menu-tras-cambio', i)

for p, r in cuenta.items(): print(f'RESUMEN Android {SDK} {p}: {sum(r)} de {len(r)}', flush=True)
e = errores(); print('RESUMEN cierres de la app:', len(e), flush=True)
