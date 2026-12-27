package dev.allayfun.lafun1.api;

/**
 * Compile-only stand-in for the LAFun1 API. Not packaged into MysticalFarms.
 * At runtime the real interface comes from the LAFun1 plugin.
 */
public interface LAFun1Api {
    void registerAddon(LAFunAddon addon);
}
