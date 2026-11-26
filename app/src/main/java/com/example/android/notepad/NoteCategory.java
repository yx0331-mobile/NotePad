package com.example.android.notepad;

/**
 * 期中实验扩展：笔记分类。
 *
 * 集中管理分类的名称与配色，列表项彩色圆点、分类筛选条、编辑页下拉框、长按菜单
 * 都从这里取值，避免各处硬编码导致不一致。
 */
public final class NoteCategory {

    /** 未指定分类时的默认显示名 */
    public static final String DEFAULT = "未分类";

    /** 筛选条上的「全部」，不是真实分类，不写入数据库 */
    public static final String FILTER_ALL = "全部";

    /** 真实分类（供编辑页选择、长按菜单设置） */
    public static final String[] ITEMS = { "工作", "学习", "生活", "灵感", DEFAULT };

    /** 筛选条显示项：全部 + 各真实分类 */
    public static final String[] FILTERS = {
            FILTER_ALL, "工作", "学习", "生活", "灵感", DEFAULT
    };

    /** 每个分类对应的主题色（与 FILTERS 顺序无关，按名称查表） */
    private static final int[] COLORS = {
            0xFF5C6BC0,  // 工作 - 靛蓝
            0xFF26A69A,  // 学习 - 青绿
            0xFFFF8F00,  // 生活 - 橙黄
            0xFF8E24AA,  // 灵感 - 紫
            0xFF90A4AE   // 未分类 - 蓝灰
    };

    private static final String[] COLOR_KEYS = { "工作", "学习", "生活", "灵感", DEFAULT };

    private NoteCategory() { }

    /** 把数据库里可能为 null / 空的值归一化成可显示名称 */
    public static String normalize(String raw) {
        if (raw == null || raw.trim().length() == 0) {
            return DEFAULT;
        }
        return raw;
    }

    /** 按分类名取主题色，未知分类回退到「未分类」灰 */
    public static int colorOf(String name) {
        String key = normalize(name);
        for (int i = 0; i < COLOR_KEYS.length; i++) {
            if (COLOR_KEYS[i].equals(key)) {
                return COLORS[i];
            }
        }
        return COLORS[COLORS.length - 1];
    }

    /** 圆形徽标里显示的单个汉字 */
    public static String initialOf(String name) {
        String key = normalize(name);
        return key.substring(0, 1);
    }
}
