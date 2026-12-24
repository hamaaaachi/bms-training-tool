package bmstrainingtool;

/** Practice theme. Everything but OMAKASE is also the category a chart is classified into. */
enum Theme {
    GACHI("ガチ押し", 0xd05a70),
    MIDSPEED("中速", 0x4f8fd0),
    HIGHSPEED("高速", 0x9674d6),
    DELAY("ディレイ", 0x3fa79d),
    OMAKASE("おまかせ", 0xcfa24a);

    final String label;
    final int rgb;

    Theme(String label, int rgb) {
        this.label = label;
        this.rgb = rgb;
    }
}
