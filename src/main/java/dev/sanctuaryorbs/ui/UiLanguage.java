package dev.sanctuaryorbs.ui;

public enum UiLanguage {
    AUTO,
    ZH_CN,
    EN_US;

    public UiLanguage next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public String resolve(String gameLanguage) {
        return this == ZH_CN
                        || this == AUTO && gameLanguage != null && gameLanguage.startsWith("zh_")
                ? "zh_cn"
                : "en_us";
    }
}
