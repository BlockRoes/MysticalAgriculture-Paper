package dev.allayfun.lafun1.api;

import java.util.Optional;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Compile-only stand-in for the LAFun1 addon contract. Not packaged into MysticalFarms.
 */
public interface LAFunAddon {
    JavaPlugin plugin();

    AddonDescriptor descriptor();

    boolean hasResourcePack();

    Optional<String> classpathResourcePack();

    void register(AddonRegistration registration);
}
