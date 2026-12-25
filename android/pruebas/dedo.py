#!/usr/bin/env python3
"""Repite muchas veces lo que falló de forma intermitente. uso: repetir.py <apk> <salida>"""
import os, random, sys
exec(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'e2e.py')).read().split('\ndef paso(')[0])
cuenta = {}
subprocess.Popen(['adb', 'logcat', '-b', 'events,main,system,crash', '-v', 'time'], stdout=open(f'{SALIDA}/eventos.txt', 'wb'))
elige = lambda: 'ResolverActivity' in sh('dumpsys window | grep mCurrentFocus')


def si_pregunta():
    """Android vuelve a preguntar cuál es la pantalla de inicio: se anota qué pasó en el sistema justo antes."""
    if not elige(): return
    print('PREGUNTA', sh('date'), 'dueño del rol:', sh('cmd role get-role-holders android.app.role.HOME', ok=False), flush=True)
    print(sh("dumpsys package preferred-activities | head -40; cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME", ok=False), flush=True)
    for l in open(f'{SALIDA}/eventos.txt', errors='replace').read().splitlines()[-60000:]:
        if re.search(r'preferred|Result set|PACKAGE_(CHANGED|REPLACED|ADDED|REMOVED)|RoleC|RoleM|RoleS|am_kill|pm_|setEnabledSetting|installd|Finsky|Staging|setComponentEnabled|PackageManager:|DevicePolicy|SetupWizard', l): print('  ', l[:260])
    sys.stdout.flush(); sys.exit(3)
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
    si_pregunta()
    n = buscar(DIA, pkg=PKG)
    return (n is not None and abs(n.x1 - reloj_x) < 4), (f'reloj en x={n.x1}, debe ser {reloj_x}' if n else 'el reloj no se ve; en pantalla: ' + str([x.texto or x.desc for x in nodos() if x.texto or x.desc][:14]) + ' | foco ' + sh("dumpsys window | grep mCurrentFocus")) + f' | cuadros {cuadros()}'


adb('install', '-r', APK, t=180); sh('settings put global mxnews_sin_metricas 1')
sh(f'cmd role add-role-holder android.app.role.HOME {PKG}' if SDK >= 29 else f'cmd package set-home-activity {PKG}/.lanzador.HomeActivity', ok=False); inicio(); time.sleep(6)
deslizar(ANCHO / 2, ALTO * .6, ANCHO / 2, ALTO * .6, 900); tocar(esperar('^Widgets$')); time.sleep(2); tocar(esperar('MX News 4×4'))
time.sleep(1); n = buscar('^crear$|^create$|^permitir$|^allow$'); n and tocar(n)
time.sleep(5); inicio(); reloj_x = esperar(DIA, pkg=PKG).x1; print('reloj en', reloj_x, 'cuadros', cuadros(), flush=True)

pagina2 = lambda: deslizar(ANCHO * .9, ALTO * .72, ANCHO * .1, ALTO * .72, 300)
# Un dedo apoyado en la pantalla mientras se toca el botón de inicio.
dedo = lambda a, x, y: sh(f'input motionevent {a} {int(x)} {int(y)}')
for i in range(8):
    pagina2(); y = ALTO * .72
    dedo('DOWN', ANCHO * .5, y); dedo('MOVE', ANCHO * .46, y); dedo('MOVE', ANCHO * .4, y); dedo('MOVE', ANCHO * .45, y)
    sh('input keyevent KEYCODE_HOME'); time.sleep(1)
    if i % 2: sh('input keyevent KEYCODE_HOME'); time.sleep(1)
    anota('inicio-con-dedo-apoyado', *en_principal()); dedo('UP', ANCHO * .45, y); time.sleep(1.5); inicio()
print('RESUMEN', 'Android', SDK, os.path.basename(APK), {p: f'{sum(r)} de {len(r)}' for p, r in cuenta.items()}, 'cierres:', len(errores()), flush=True)
sys.exit(0 if all(all(r) for r in cuenta.values()) else 1)
