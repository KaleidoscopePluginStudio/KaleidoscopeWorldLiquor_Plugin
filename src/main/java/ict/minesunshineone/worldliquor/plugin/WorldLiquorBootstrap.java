package ict.minesunshineone.worldliquor.plugin;

import io.papermc.paper.plugin.bootstrap.BootstrapContext;
import io.papermc.paper.plugin.bootstrap.PluginBootstrap;
import net.kaleidoscope.lib.plugin.SourceDataBootstrap;

public final class WorldLiquorBootstrap implements PluginBootstrap {
    @Override
    public void bootstrap(BootstrapContext context) {
        SourceDataBootstrap.register(context, "source-data.zip", "world_liquor");
    }
}
