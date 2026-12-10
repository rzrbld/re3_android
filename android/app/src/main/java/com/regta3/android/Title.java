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

    public static final List<Title> ALL = Arrays.asList(GTA3, VC);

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

    public static Title byId(String id) {
        for (Title t : ALL) {
            if (t.id.equals(id)) {
                return t;
            }
        }
        return null;
    }

    /** Files that would prove this folder is actually a different title. */
    public List<String> otherSignatureFiles() {
        for (Title t : ALL) {
            if (t != this) {
                return t.signatureFiles;
            }
        }
        throw new IllegalStateException();
    }
}
