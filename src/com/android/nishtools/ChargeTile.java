package com.android.nishtools;

import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Control Center tile: a tap cycles the charging speed 15 -> 33 -> 90 -> Top speed; the daemon applies it at once. */
public class ChargeTile extends TileService {
    @Override
    public void onStartListening() {
        paint();
    }

    @Override
    public void onClick() {
        ThermalConfig tc = ThermalConfig.get(this);
        // -1 for a custom current: start over at 15 W
        int i = ThermalConfig.speedIndex(tc.chargeMaxMa(), tc.chargeTopSpeed());
        int next = (i + 1) % ThermalConfig.SPEED_MA.length;
        tc.setCharge(ThermalConfig.SPEED_MA[next], ThermalConfig.SPEED_TOP[next]);
        paint();
    }

    private void paint() {
        Tile t = getQsTile();
        if (t == null) return;
        ThermalConfig tc = ThermalConfig.get(this);
        // the value is the label: ColorOS' Control Center shows no subtitles
        t.setLabel(ThermalConfig.speedLabel(tc.chargeMaxMa(), tc.chargeTopSpeed()));
        t.setSubtitle("Charging");
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_bolt));
        t.setState(Tile.STATE_ACTIVE);
        t.updateTile();
    }
}
