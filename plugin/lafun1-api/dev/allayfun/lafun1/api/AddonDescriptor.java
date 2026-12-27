package dev.allayfun.lafun1.api;

/**
 * Compile-only stand-in for the LAFun1 addon descriptor. Not packaged into MysticalFarms.
 */
public final class AddonDescriptor {
    private final String id;
    private final String name;
    private final String version;

    public AddonDescriptor(String id, String name, String version) {
        this.id = id;
        this.name = name;
        this.version = version;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public String version() {
        return version;
    }
}
