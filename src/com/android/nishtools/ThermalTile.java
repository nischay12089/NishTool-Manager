package com.android.nishtools;

import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;
import java.util.Arrays;
import java.util.List;

/** Control Center tile: a tap cycles the thermal profile, in the order people reach for them. */
public class ThermalTile extends TileService {
    private static final List<String> CYCLE =
            List.of("auto", "gaming", "performance", "balanced", "battery", "nolimits");

    @Override
    public void onStartListening() {
        paint();
    }

    @Override
    public void onClick() {
        ThermalConfig tc = ThermalConfig.get(this);
        int i = CYCLE.indexOf(tc.profile()); // -1 for a fixed sconfig: the next tap goes back to Auto
        tc.setProfile(CYCLE.get((i + 1) % CYCLE.size()));
        paint();
    }

    private void paint() {
        Tile t = getQsTile();
        if (t == null) return;
        String p = ThermalConfig.get(this).profile();
        int i = Arrays.asList(ThermalConfig.PROFILE_IDS).indexOf(p);
        // the value is the label: ColorOS' Control Center shows no subtitles
        t.setLabel(i >= 0 ? MainActivity.TILE_LABELS[i] : "sconfig " + p.substring("sconfig:".length()));
        t.setSubtitle("Thermal");
        t.setIcon(Icon.createWithResource(this, R.drawable.ic_thermo));
        t.setState(Tile.STATE_ACTIVE);
        t.updateTile();
    }
}
