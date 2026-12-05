package com.evsuite.launcher;

import androidx.annotation.DrawableRes;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

/**
 * Every value the metrics page can show — head unit and vehicle in one list.
 *
 * <p>The constant name is the persisted key: renaming one drops it from the pages of every
 * driver who had chosen it, so a label change belongs in {@code strings.xml}, never here.
 *
 * <p>{@link #vehicle} is not cosmetic. It decides whether the page builds EVHardware's
 * telemetry reader at all: a driver whose page holds only head-unit cards never binds the
 * vehicle layer, exactly as the standalone vehicle page used not to. It is also what the
 * picker groups by, which is why the two blocks below are declared in display order.
 *
 * <p>The vehicle entries are the ones this launcher can actually read: the SAIC vendor
 * services, which are bound AIDL interfaces needing no car permission, plus the gear position,
 * which EVHardware reads the same vendor way. The standard AAOS properties are gone — every one
 * of them is gated behind a car permission this app does not hold and does not request, so they
 * could only ever have rendered {@code —} on this car. Offering a card that cannot answer is
 * worse than not offering it. See {@code docs/CR-011-metrics-page.md}.
 */
public enum Metric {

    // Head unit. Permission-free reads, except the two data-usage windows (which fall back to
    // the since-boot counter without the usage-stats permission) and WEATHER, which is the
    // only card in the catalogue that needs a runtime permission and a position — see
    // docs/CR-011-metrics-page.md.
    DEVICE(R.string.sys_device, false, R.drawable.ic_metric_info, 0, Style.NUMBER, 0),
    CHIPSET(R.string.metric_chipset, false, R.drawable.ic_metric_cpu, 0, Style.NUMBER, 0),
    CPU_LOAD(R.string.metric_cpu_load, false, R.drawable.ic_metric_cpu, Style.GAUGE | Style.CHART, Style.CHART, 1),
    CPU_TEMP(R.string.metric_cpu_temp, false, R.drawable.ic_metric_temp, Style.GAUGE | Style.CHART, Style.CHART, 1),
    MEMORY(R.string.sys_memory, false, R.drawable.ic_metric_memory, Style.GAUGE | Style.CHART, Style.GAUGE, 1),
    STORAGE(R.string.sys_storage, false, R.drawable.ic_metric_storage, Style.GAUGE, Style.GAUGE, 1),
    NETWORK(R.string.sys_network, false, R.drawable.ic_metric_network, 0, Style.NUMBER, 0),
    WIFI_SIGNAL(R.string.metric_wifi_signal, false, R.drawable.ic_metric_network, Style.GAUGE | Style.CHART, Style.GAUGE, -1),
    THROUGHPUT(R.string.metric_throughput, false, R.drawable.ic_metric_network, Style.CHART, Style.CHART, 0),
    IP_ADDRESS(R.string.metric_ip_address, false, R.drawable.ic_metric_network, 0, Style.NUMBER, 0),
    DATA_TODAY(R.string.metric_data_today, false, R.drawable.ic_metric_network, 0, Style.NUMBER, 0),
    DATA_MONTH(R.string.metric_data_month, false, R.drawable.ic_metric_network, 0, Style.NUMBER, 0),
    DATA_SINCE_BOOT(R.string.metric_data_since_boot, false, R.drawable.ic_metric_network, 0, Style.NUMBER, 0),
    MEDIA_VOLUME(R.string.metric_media_volume, false, R.drawable.ic_metric_volume, Style.GAUGE, Style.GAUGE, 0),
    BRIGHTNESS(R.string.metric_brightness, false, R.drawable.ic_metric_sun, Style.GAUGE, Style.GAUGE, 0),
    DATE(R.string.metric_date, false, R.drawable.ic_metric_clock, 0, Style.NUMBER, 0),
    TIME(R.string.metric_time, false, R.drawable.ic_metric_clock, 0, Style.NUMBER, 0),
    WEATHER(R.string.metric_weather, false, R.drawable.ic_metric_weather, 0, Style.NUMBER, 0),
    UPTIME(R.string.metric_uptime, false, R.drawable.ic_metric_clock, 0, Style.NUMBER, 0),
    ANDROID_VERSION(R.string.metric_android_version, false, R.drawable.ic_metric_info, 0, Style.NUMBER, 0),
    KERNEL(R.string.metric_kernel, false, R.drawable.ic_metric_info, 0, Style.NUMBER, 0),
    SCREEN(R.string.metric_screen, false, R.drawable.ic_metric_info, 0, Style.NUMBER, 0),
    LAUNCHER_VERSION(R.string.metric_launcher_version, false, R.drawable.ic_metric_info, 0, Style.NUMBER, 0),

    // Vehicle — the fields of EVHardware's EnergySnapshot the vendor services answer.
    SOC(R.string.veh_charge, true, R.drawable.ic_metric_battery, Style.GAUGE | Style.CHART, Style.GAUGE, -1),
    RANGE(R.string.veh_range, true, R.drawable.ic_metric_range, Style.CHART, Style.NUMBER, 0),
    CHARGING(R.string.veh_charging, true, R.drawable.ic_metric_bolt, 0, Style.NUMBER, 0),
    ENERGY_USED(R.string.metric_energy_used, true, R.drawable.ic_metric_bolt, Style.CHART, Style.NUMBER, 0),
    ENERGY_REGEN(R.string.metric_energy_regen, true, R.drawable.ic_metric_regen, Style.CHART, Style.NUMBER, 0),
    REGEN_SHARE(R.string.metric_regen_share, true, R.drawable.ic_metric_regen, Style.GAUGE, Style.GAUGE, 0),
    OUTSIDE_TEMP(R.string.metric_outside_temp, true, R.drawable.ic_metric_temp, Style.CHART, Style.NUMBER, 0),
    PARKED(R.string.metric_parked, true, R.drawable.ic_metric_car, 0, Style.NUMBER, 0),
    WINDOWS(R.string.metric_windows, true, R.drawable.ic_metric_window, Style.GAUGE, Style.NUMBER, 1),
    CLIMATE_POWER(R.string.metric_climate_power, true, R.drawable.ic_metric_fan, 0, Style.NUMBER, 0),
    CLIMATE_AC(R.string.metric_climate_ac, true, R.drawable.ic_metric_fan, 0, Style.NUMBER, 0),
    CLIMATE_AUTO(R.string.metric_climate_auto, true, R.drawable.ic_metric_fan, 0, Style.NUMBER, 0),
    CLIMATE_ECON(R.string.metric_climate_econ, true, R.drawable.ic_metric_fan, 0, Style.NUMBER, 0),
    CLIMATE_RECIRC(R.string.metric_climate_recirc, true, R.drawable.ic_metric_fan, 0, Style.NUMBER, 0),
    CLIMATE_FAN(R.string.metric_climate_fan, true, R.drawable.ic_metric_fan, Style.GAUGE, Style.GAUGE, 0),
    CLIMATE_DRIVER_TEMP(R.string.metric_climate_driver, true, R.drawable.ic_metric_temp, 0, Style.NUMBER, 0),
    CLIMATE_PASSENGER_TEMP(R.string.metric_climate_passenger, true, R.drawable.ic_metric_temp, 0, Style.NUMBER, 0);

    /** Card styles, also the bits of {@link #styles}. Stored by value: never renumber. */
    public static final class Style {
        public static final int NUMBER = 0;
        public static final int GAUGE = 1;
        public static final int CHART = 2;

        private Style() {
        }
    }

    @StringRes
    public final int labelRes;

    /** True when reading it goes through EVHardware rather than the head unit itself. */
    public final boolean vehicle;

    @DrawableRes
    public final int iconRes;

    /** Bit set of {@link Style#GAUGE} and {@link Style#CHART}: the visuals this reading can feed. */
    public final int styles;

    /** What the card shows until the driver picks another style. */
    public final int defaultStyle;

    /**
     * Which end of the gauge is the bad one: 1 high (load, heat, an open window), -1 low
     * (charge, signal), 0 neither. Only colours the arc; the text always says the value.
     */
    public final int alarm;

    Metric(@StringRes int labelRes, boolean vehicle, @DrawableRes int iconRes, int styles,
            int defaultStyle, int alarm) {
        this.labelRes = labelRes;
        this.vehicle = vehicle;
        this.iconRes = iconRes;
        this.styles = styles;
        this.defaultStyle = defaultStyle;
        this.alarm = alarm;
    }

    /** True when the card can be drawn in {@code style}; plain numbers always can. */
    public boolean offers(int style) {
        return style == Style.NUMBER || (styles & style) != 0;
    }

    /** The section the picker files this metric under. */
    @StringRes
    public int groupRes() {
        return vehicle ? R.string.metric_group_vehicle : R.string.metric_group_system;
    }

    /** The metric a stored key names, or null when the key is from an older/newer build. */
    @Nullable
    public static Metric byKey(String key) {
        for (Metric metric : values()) {
            if (metric.name().equals(key)) {
                return metric;
            }
        }
        return null;
    }
}
