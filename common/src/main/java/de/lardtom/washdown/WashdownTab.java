package de.lardtom.washdown;

import de.lardtom.washdown.registry.WashdownItems;
import de.lardtom.washdown.water.WaterRegistry;
import de.lardtom.propwash.api.PropwashApi;
import de.lardtom.propwash.api.registry.ExtensionTab;
import de.lardtom.propwash.api.registry.TabSection;

import java.util.Optional;

public final class WashdownTab {
    public static final String NAME_KEY = "itemGroup." + Washdown.MOD_ID;

    private static ExtensionTab tab;

    private WashdownTab() {
    }

    public static synchronized ExtensionTab init() {
        if (tab == null) {
            tab = PropwashApi.extensionTab(Washdown.MOD_ID).icon(WashdownItems.WD4_ID).order(TabSection.ENTRIES);
            tab.add(WashdownItems::creativeStacks);
            tab.add(WaterRegistry::creativeStacks);
        }
        return tab;
    }

    public static synchronized Optional<ExtensionTab> tab() {
        return Optional.ofNullable(tab);
    }
}
