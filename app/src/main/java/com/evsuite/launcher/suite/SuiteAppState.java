package com.evsuite.launcher.suite;

final class SuiteAppState {
    enum Action { NONE, OPEN, INSTALL, UPDATE }

    final String name;
    final String packageName;
    /**
     * SHA-256 of the one certificate a third-party app must carry, or null for a suite app,
     * which must share EVLauncher's own key instead.
     */
    final String thirdPartySigner;
    /** The unstable build ({@code <id>.unstable}), installed next to the stable app. */
    final boolean beta;
    /**
     * The driver asked for betas. A suite entry is then followed by its unstable build; a
     * third-party entry has one package only, so its prereleases become its updates.
     */
    boolean betaEnabled;
    String installedVersion;
    long installedVersionCode = -1;
    boolean disabled;
    String localVersion;
    String changelog;
    String downloadUrl;
    /** What the offered APK must hash to, as GitHub publishes it; null when it does not. */
    String sha256;
    /** The offered APK comes from a GitHub prerelease. */
    boolean prerelease;
    /** The offered APK is already in the private cache, verified. */
    boolean downloaded;
    Action action = Action.NONE;

    SuiteAppState(String name, String packageName) {
        this(name, packageName, null);
    }

    SuiteAppState(String name, String packageName, String thirdPartySigner) {
        this(name, packageName, thirdPartySigner, false);
    }

    SuiteAppState(String name, String packageName, String thirdPartySigner, boolean beta) {
        this.name = name;
        this.packageName = packageName;
        this.thirdPartySigner = thirdPartySigner;
        this.beta = beta;
    }

    /** Offers {@link #localVersion}: an install, an update, or nothing when it is not newer. */
    void offerLocalVersion() {
        if (installedVersion == null) action = Action.INSTALL;
        else if (VersionOrder.isNewer(localVersion, installedVersion)) action = Action.UPDATE;
    }

    boolean isOffered() {
        return action == Action.INSTALL || action == Action.UPDATE;
    }

    /** Every entry has the switch, except the unstable row that the switch itself adds. */
    boolean canOfferBeta() {
        return !beta;
    }
}
