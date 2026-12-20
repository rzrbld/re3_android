package com.regta3.android;

import java.util.Arrays;
import java.util.List;

/**
 * Static description of a supported title. The engine identifies itself to
 * SDL through the shared library name; the required files come from what the
 * engine actually opens at start-up (see docs/BASELINES.md).
 */
public final class Title {
    public static final Title GTA3 = new Title(
            "gta3", "GTA III", "re3", "re3",
            Gta3Activity.class,
            Arrays.asList(
                    "gta3.exe",
                    "data/gta3.dat",
                    "data/default.dat",
                    "data/surface.dat",
                    "models/gta3.img",
                    "models/gta3.dir",
                    "models/txd.img",
                    "models/coll/peds.col",
                    "models/hud.txd",
                    "anim/ped.ifp",
                    "anim/cuts.img",
                    "audio/sfx.SDT",
                    "audio/sfx.RAW"),
            Arrays.asList("gta3.exe", "data/gta3.dat"));

    public static final Title VC = new Title(
            "vc", "Vice City", "reVC", "reVC",
            VcActivity.class,
            Arrays.asList(
                    "gta-vc.exe",
                    "data/gta_vc.dat",
                    "data/default.dat",
                    "data/surface.dat",
                    "models/gta3.img",
                    "models/gta3.dir",
                    "models/coll/peds.col",
                    "models/hud.txd",
                    "anim/ped.ifp",
                    "anim/cuts.img",
                    "audio/sfx.SDT",
                    "audio/sfx.RAW"),
            Arrays.asList("gta-vc.exe", "data/gta_vc.dat"));

    // sa_modern needs the original PC 1.0 data, including the scripts.
    // The executable isn't used and the directory is inside gta3.img.
    public static final Title SA = new Title(
            "sa", "San Andreas", "re3:SA", "re3sa",
            SaActivity.class,
            Arrays.asList(
                    "data/gta.dat", "data/default.dat", "data/handling.cfg",
                    "data/script/main.scm", "data/script/script.img",
                    "models/gta3.img", "models/gta_int.img", "models/player.img",
                    "models/hud.txd", "models/fonts.txd", "models/particle.txd",
                    "anim/ped.ifp", "anim/anim.img", "anim/cuts.img",
                    "audio/CONFIG/BankLkup.dat", "audio/CONFIG/EventVol.dat",
                    "audio/SFX/GENRL", "audio/STREAMS/AA", "text/american.gxt"),
            Arrays.asList("data/gta.dat", "models/gta_int.img"));

    public static final List<Title> ALL = Arrays.asList(GTA3, VC, SA);

    public final String id;
    public final String name;
    public final String portName;
    public final String library;
    public final Class<?> activity;
    public final List<String> requiredFiles;
    public final List<String> signatureFiles;

    private Title(String id, String name, String portName, String library, Class<?> activity,
                  List<String> requiredFiles, List<String> signatureFiles) {
        this.id = id;
        this.name = name;
        this.portName = portName;
        this.library = library;
        this.activity = activity;
        this.requiredFiles = requiredFiles;
        this.signatureFiles = signatureFiles;
    }

    // Retain the existing shared screen selection for re3 and reVC.
    public String displayPreference() {
        return this == SA ? "display_id_sa" : "display_id";
    }

    public static Title byId(String id) {
        for (Title t : ALL) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }
}
