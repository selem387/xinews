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

# ¿El resaltado de los tres puntos distingue un toque que llegó de uno que no?
modo = lambda: ' '.join(re.findall(r'(?:TouchMode|InTouchMode|inTouchMode)[^\n]{0,40}', sh('dumpsys input; dumpsys window | grep -i touchmode')))[:300]
tecla('KEYCODE_HOME'); abre(); nodos(); foto('a-tras-tecla'); print('tras tecla de inicio:', modo(), flush=True)
sh(f'input tap {ANCHO // 3} {int(ALTO * .083)}'); time.sleep(1); foto('b-tras-toque'); print('tras un toque:', modo(), flush=True)
