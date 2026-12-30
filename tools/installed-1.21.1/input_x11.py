"""Test input on a private Xvfb framebuffer only. No host desktop or clipboard access."""
import ctypes as c
import os
import subprocess
import time

class Event(c.Structure):
    _fields_ = [('type',c.c_int), ('serial',c.c_ulong), ('sent',c.c_int),
                ('display',c.c_void_p), ('window',c.c_ulong), ('message',c.c_ulong),
                ('format',c.c_int), ('data',c.c_long*5),('padding',c.c_long*24)]

class Driver:
    def __init__(self):
        if os.environ['DISPLAY'] != ':87':
            raise RuntimeError("Expected private Xvfb :87")
        server = subprocess.check_output(['ps','-C','Xvfb','-o','args='],text=True)
        if 'Xvfb :87 ' not in server:
            raise RuntimeError("Missing private framebuffer")
        self.x = c.CDLL('libX11.so.6')
        self.test = c.CDLL('libXtst.so.6')
        self.x.XOpenDisplay.restype=c.c_void_p
        self.d=c.c_void_p(self.x.XOpenDisplay(None))
        if not self.d:
            raise RuntimeError("Display unavailable")

    def key(self,key):
        special = {' ':'space','-':'minus','/':'slash','.':'period',':':'semicolon','~':'grave','_':'minus','@':'2'}
        shift=key in ('@','~','_',':') or len(key)==1 and key.isupper()
        def press(s,down):
            symbol=self.x.XStringToKeysym(s.encode())
            code=self.x.XKeysymToKeycode(self.d,symbol)
            if not code:
                raise RuntimeError(s)
            self.test.XTestFakeKeyEvent(self.d,code,down,0)
        if shift: press('Shift_L',1)
        s=special.get(key,key.lower() if len(key)==1 else key)
        press(s,1)
        press(s,0)
        if shift: press('Shift_L',0)
        self.x.XFlush(self.d)

    def command(self,command):
        self.key('/')
        time.sleep(1.8)
        for char in command:
            self.key(char)
            time.sleep(.012)
        self.key('Return')
        time.sleep(2.2)

    def close(self):
        window=c.c_ulong()
        self.x.XGetInputFocus(self.d,c.byref(window),c.byref(c.c_int()))
        if window.value<2:
            raise RuntimeError("Minecraft window is not focused")
        e=Event()
        e.type=33
        e.window=window.value
        e.message=self.x.XInternAtom(self.d,b'WM_PROTOCOLS',0)
        e.format=32
        e.data[0]=self.x.XInternAtom(self.d,b'WM_DELETE_WINDOW',0)
        self.x.XSendEvent(self.d,window,0,0,c.byref(e))
        self.x.XFlush(self.d)
