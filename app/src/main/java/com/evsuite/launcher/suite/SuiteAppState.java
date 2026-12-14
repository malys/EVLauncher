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
    /** On a stable suite entry: the driver asked to see its unstable build too. */
    boolean betaEnabled;
    String installedVersion;
    long installedVersionCode = -1;
    boolean disabled;
    String localVersion;
    String changelog;
    String downloadUrl;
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

    /** Only EVSuite apps publish an unstable build; third-party apps stay stable-only. */
    boolean canOfferBeta() {
        return thirdPartySigner == null && !beta;
    }
}
