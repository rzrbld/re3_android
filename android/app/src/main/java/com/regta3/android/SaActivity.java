package com.regta3.android;

/** SDL entry point for sa_modern, in its own process. */
public final class SaActivity extends GameActivity {
    @Override
    protected String[] getArguments() {
        return new String[]{GameFolders.gamePath(this, Title.SA),
                GameFolders.configDir(this, Title.SA).getAbsolutePath(),
                Renderer.byId(getIntent().getStringExtra(EXTRA_RENDERER)).id};
    }
}
