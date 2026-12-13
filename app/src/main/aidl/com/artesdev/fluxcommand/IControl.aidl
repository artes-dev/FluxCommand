package com.artesdev.fluxcommand;
import android.os.Bundle;
interface IControl {
    void destroy() = 16777114;
    Bundle capabilities() = 1;
    Bundle stopApp(String packageName) = 2;
    Bundle freezeApp(String packageName, boolean disable) = 3;
    Bundle readDisplay(int field) = 4;
    Bundle setBrightness(int level) = 5;
    Bundle setAdaptive(boolean enabled) = 6;
    Bundle setTimeout(int millis) = 7;
    Bundle setRotation(boolean enabled) = 8;
    Bundle setNight(int mode) = 9;
    Bundle readDns() = 10;
    Bundle setDns(String mode, String hostname) = 11;
}
