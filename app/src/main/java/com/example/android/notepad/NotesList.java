/*
 * Copyright (C) 2007 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.example.android.notepad;

import com.example.android.notepad.NotePad;

import android.app.AlertDialog;
import android.app.ListActivity;
import android.content.ClipboardManager;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.ContextMenu;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ContextMenu.ContextMenuInfo;
import android.widget.AdapterView;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.SimpleCursorAdapter;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;


/**
 * Displays a list of notes. Will display notes from the {@link Uri}
 * provided in the incoming Intent if there is one, otherwise it defaults to displaying the
 * contents of the {@link NotePadProvider}.
 *
 * 期中实验扩展：
 *  - 必做1：列表项显示修改时间戳
 *  - 必做2：按标题/内容实时搜索
 *  - 扩展1：笔记置顶（pinned）
 *  - 扩展2：切换排序方式（按修改时间 / 按标题 / 按分类）
 *  - 扩展：UI 美化（主题色 + 卡片式列表 + 分类彩色徽标）
 *  - 扩展：笔记分类（列表项标签 + 顶部分类筛选 + 长按改分类）
 */
public class NotesList extends ListActivity {

    private static final String TAG = "NotesList";

    /** 排序模式：0 按修改时间，1 按标题，2 按分类 */
    private static final int SORT_MODIFIED = 0;
    private static final int SORT_TITLE = 1;
    private static final int SORT_CATEGORY = 2;

    /**
     * The columns needed by the cursor adapter
     */
    private static final String[] PROJECTION = new String[] {
            NotePad.Notes._ID,                              // 0
            NotePad.Notes.COLUMN_NAME_TITLE,                // 1
            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,    // 2
            NotePad.Notes.COLUMN_NAME_PINNED,               // 3
            NotePad.Notes.COLUMN_NAME_CATEGORY              // 4
    };

    /** The index of the title column */
    private static final int COLUMN_INDEX_TITLE = 1;

    /** 当前搜索关键字，空串表示不过滤 */
    private String mSearchText = "";

    /** 当前分类筛选：null = 全部，否则为具体分类名 */
    private String mCategoryFilter = null;

    /** 当前排序模式 */
    private int mSortMode = SORT_MODIFIED;

    private SimpleCursorAdapter mAdapter;
    private LinearLayout mCategoryBar;
    private float mDensity;

    /**
     * onCreate is called when Android starts this Activity from scratch.
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 使用自定义列表布局：根布局带 fitsSystemWindows，避免 Android 15+
        // 强制全屏延伸时第一条笔记被状态栏/标题栏遮挡。
        setContentView(R.layout.notes_list);

        mDensity = getResources().getDisplayMetrics().density;

        // The user does not need to hold down the key to use menu shortcuts.
        setDefaultKeyMode(DEFAULT_KEYS_SHORTCUT);

        Intent intent = getIntent();
        if (intent.getData() == null) {
            intent.setData(NotePad.Notes.CONTENT_URI);
        }

        // 长按列表项弹出上下文菜单（打开/复制/置顶/改分类/删除）
        getListView().setOnCreateContextMenuListener(this);

        // 列表项：标题 + 时间 + 分类标签 + 分类徽标，均由 ViewBinder 自定义绑定
        String[] dataColumns = {
                NotePad.Notes.COLUMN_NAME_TITLE,
                NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE,
                NotePad.Notes.COLUMN_NAME_CATEGORY,
                NotePad.Notes.COLUMN_NAME_CATEGORY
        };
        int[] viewIDs = {
                android.R.id.text1,
                R.id.note_time,
                R.id.note_category,
                R.id.note_badge
        };

        mAdapter = new SimpleCursorAdapter(
                      this,
                      R.layout.noteslist_item,
                      null,               // cursor 由 refreshList() 提供
                      dataColumns,
                      viewIDs
              );

        mAdapter.setViewBinder(new SimpleCursorAdapter.ViewBinder() {
            @Override
            public boolean setViewValue(View view, Cursor cursor, int columnIndex) {
                int catIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_CATEGORY);
                String category = NoteCategory.normalize(
                        catIndex >= 0 ? cursor.getString(catIndex) : null);
                int color = NoteCategory.colorOf(category);

                if (view.getId() == android.R.id.text1) {
                    String title = cursor.getString(cursor.getColumnIndex(
                            NotePad.Notes.COLUMN_NAME_TITLE));
                    if (title == null || title.length() == 0) {
                        title = "(无标题)";
                    }
                    // 置顶笔记标题前显示 ★
                    int pinIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_PINNED);
                    boolean pinned = pinIndex >= 0 && cursor.getInt(pinIndex) == 1;
                    ((TextView) view).setText(pinned ? "★ " + title : title);
                    return true;

                } else if (view.getId() == R.id.note_time) {
                    int timeIndex = cursor.getColumnIndex(
                            NotePad.Notes.COLUMN_NAME_MODIFICATION_DATE);
                    if (timeIndex < 0 || cursor.isNull(timeIndex)) {
                        ((TextView) view).setText("");
                    } else {
                        long millis = cursor.getLong(timeIndex);
                        CharSequence formatted = android.text.format.DateFormat.format(
                                "yyyy-MM-dd HH:mm", millis);
                        ((TextView) view).setText(formatted);
                    }
                    return true;

                } else if (view.getId() == R.id.note_category) {
                    TextView tv = (TextView) view;
                    tv.setText(category);
                    GradientDrawable bg = new GradientDrawable();
                    bg.setShape(GradientDrawable.RECTANGLE);
                    bg.setColor(color);
                    bg.setCornerRadius(14 * mDensity);
                    tv.setBackground(bg);
                    return true;

                } else if (view.getId() == R.id.note_badge) {
                    TextView tv = (TextView) view;
                    tv.setText(NoteCategory.initialOf(category));
                    GradientDrawable bg = new GradientDrawable();
                    bg.setShape(GradientDrawable.OVAL);
                    bg.setColor(color);
                    tv.setBackground(bg);
                    return true;
                }
                return false;
            }
        });

        setListAdapter(mAdapter);

        // 必做2：搜索框，输入时实时过滤标题和内容
        final EditText searchInput = (EditText) findViewById(R.id.search_input);
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) { }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) { }

            @Override
            public void afterTextChanged(Editable s) {
                mSearchText = s == null ? "" : s.toString();
                refreshList();
            }
        });

        // 清空搜索
        findViewById(R.id.search_clear).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                searchInput.setText("");
            }
        });

        // 扩展：顶部分类筛选条
        mCategoryBar = (LinearLayout) findViewById(R.id.category_bar);
        buildCategoryBar();

        refreshList();
    }

    /** 动态生成一行分类筛选 chip：全部 / 工作 / 学习 / 生活 / 灵感 / 未分类 */
    private void buildCategoryBar() {
        mCategoryBar.removeAllViews();
        for (int i = 0; i < NoteCategory.FILTERS.length; i++) {
            final String filter = NoteCategory.FILTERS[i];
            final boolean isAll = NoteCategory.FILTER_ALL.equals(filter);
            final TextView chip = new TextView(this);
            chip.setText(filter);
            chip.setTextSize(13);
            chip.setSingleLine(true);
            int padH = (int) (14 * mDensity);
            int padV = (int) (7 * mDensity);
            chip.setPadding(padH, padV, padH, padV);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMargins((int) (4 * mDensity), 0, (int) (4 * mDensity), 0);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    mCategoryFilter = isAll ? null : filter;
                    updateCategoryBarSelection();
                    refreshList();
                }
            });
            mCategoryBar.addView(chip);
        }
        updateCategoryBarSelection();
    }

    /** 刷新筛选条选中态（选中项实心主题色，其余浅灰） */
    private void updateCategoryBarSelection() {
        for (int i = 0; i < mCategoryBar.getChildCount(); i++) {
            TextView chip = (TextView) mCategoryBar.getChildAt(i);
            String filter = NoteCategory.FILTERS[i];
            boolean isAll = NoteCategory.FILTER_ALL.equals(filter);
            boolean selected = isAll
                    ? mCategoryFilter == null
                    : filter.equals(mCategoryFilter);
            chip.setBackgroundResource(selected
                    ? R.drawable.bg_chip_selected : R.drawable.bg_chip_normal);
            chip.setTextColor(getResources().getColor(selected
                    ? R.color.chip_selected_text : R.color.chip_normal_text));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 从编辑页返回时刷新，保证新标题、新时间戳、置顶状态、分类立刻可见
        refreshList();
    }

    @Override
    protected void onDestroy() {
        if (mAdapter != null) {
            mAdapter.changeCursor(null);   // 关闭 cursor
        }
        super.onDestroy();
    }

    /**
     * 按当前搜索关键字、分类筛选和排序方式重新查询，并替换 adapter 的 cursor。
     * 使用 changeCursor() 会自动关闭旧 cursor，避免泄漏。
     */
    private void refreshList() {
        if (mAdapter == null) {
            return;
        }

        StringBuilder where = new StringBuilder();
        List<String> args = new ArrayList<String>();

        // 搜索：标题或正文模糊匹配（参数化，避免 SQL 注入 / 引号问题）
        if (!TextUtils.isEmpty(mSearchText)) {
            where.append("(").append(NotePad.Notes.COLUMN_NAME_TITLE)
                    .append(" LIKE ? OR ")
                    .append(NotePad.Notes.COLUMN_NAME_NOTE).append(" LIKE ?)");
            String like = "%" + mSearchText + "%";
            args.add(like);
            args.add(like);
        }

        // 分类筛选：与搜索条件 AND 组合
        if (mCategoryFilter != null) {
            if (where.length() > 0) {
                where.append(" AND ");
            }
            if (NoteCategory.DEFAULT.equals(mCategoryFilter)) {
                // 兼容升级前没有 category 值的旧数据
                where.append("(").append(NotePad.Notes.COLUMN_NAME_CATEGORY)
                        .append(" IS NULL OR ")
                        .append(NotePad.Notes.COLUMN_NAME_CATEGORY)
                        .append(" = '' OR ")
                        .append(NotePad.Notes.COLUMN_NAME_CATEGORY).append(" = ?)");
            } else {
                where.append(NotePad.Notes.COLUMN_NAME_CATEGORY).append(" = ?");
            }
            args.add(mCategoryFilter);
        }

        String selection = where.length() > 0 ? where.toString() : null;
        String[] selectionArgs = args.isEmpty()
                ? null : args.toArray(new String[args.size()]);

        String sortOrder;
        switch (mSortMode) {
            case SORT_TITLE:
                sortOrder = NotePad.Notes.SORT_BY_TITLE;
                break;
            case SORT_CATEGORY:
                sortOrder = NotePad.Notes.SORT_BY_CATEGORY;
                break;
            default:
                sortOrder = NotePad.Notes.DEFAULT_SORT_ORDER;
                break;
        }

        Cursor cursor = getContentResolver().query(
                getIntent().getData(),   // 笔记集合 URI
                PROJECTION,
                selection,
                selectionArgs,
                sortOrder
        );

        if (cursor != null) {
            mAdapter.changeCursor(cursor);
        }

        // 无结果时按当前过滤条件给出专门提示
        TextView emptyView = (TextView) findViewById(android.R.id.empty);
        if (emptyView != null) {
            if (!TextUtils.isEmpty(mSearchText)) {
                emptyView.setText(R.string.empty_search_result);
            } else if (mCategoryFilter != null) {
                emptyView.setText(R.string.empty_category_result);
            } else {
                emptyView.setText(R.string.empty_notes);
            }
        }
    }

    /**
     * Sets up the options menu (New note / Paste / 排序).
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_options_menu, menu);

        Intent intent = new Intent(null, getIntent().getData());
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);

        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        super.onPrepareOptionsMenu(menu);

        ClipboardManager clipboard = (ClipboardManager)
                getSystemService(Context.CLIPBOARD_SERVICE);

        MenuItem mPasteItem = menu.findItem(R.id.menu_paste);
        if (mPasteItem != null) {
            mPasteItem.setEnabled(clipboard != null && clipboard.hasPrimaryClip());
        }

        // 排序按钮显示"下一步将切换到哪种排序"
        MenuItem sortItem = menu.findItem(R.id.menu_sort);
        if (sortItem != null) {
            switch (mSortMode) {
                case SORT_TITLE:
                    sortItem.setTitle(R.string.menu_sort_category);
                    break;
                case SORT_CATEGORY:
                    sortItem.setTitle(R.string.menu_sort_modified);
                    break;
                default:
                    sortItem.setTitle(R.string.menu_sort_title);
                    break;
            }
        }

        final boolean haveItems = getListAdapter().getCount() > 0;

        if (haveItems) {
            Uri uri = ContentUris.withAppendedId(getIntent().getData(), getSelectedItemId());

            Intent[] specifics = new Intent[1];
            specifics[0] = new Intent(Intent.ACTION_EDIT, uri);

            MenuItem[] items = new MenuItem[1];

            Intent intent = new Intent(null, uri);
            intent.addCategory(Intent.CATEGORY_ALTERNATIVE);

            menu.addIntentOptions(
                Menu.CATEGORY_ALTERNATIVE,
                Menu.NONE,
                Menu.NONE,
                null,
                specifics,
                intent,
                Menu.NONE,
                items
            );

            if (items[0] != null) {
                items[0].setShortcut('1', 'e');
            }
        } else {
            menu.removeGroup(Menu.CATEGORY_ALTERNATIVE);
        }

        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.menu_add) {
            startActivity(new Intent(Intent.ACTION_INSERT, getIntent().getData()));
            return true;
        } else if (id == R.id.menu_paste) {
            startActivity(new Intent(Intent.ACTION_PASTE, getIntent().getData()));
            return true;
        } else if (id == R.id.menu_sort) {
            // 扩展：三种排序方式循环切换
            mSortMode = (mSortMode + 1) % 3;
            int toast;
            switch (mSortMode) {
                case SORT_TITLE:
                    toast = R.string.toast_sort_title;
                    break;
                case SORT_CATEGORY:
                    toast = R.string.toast_sort_category;
                    break;
                default:
                    toast = R.string.toast_sort_modified;
                    break;
            }
            Toast.makeText(this, toast, Toast.LENGTH_SHORT).show();
            refreshList();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    /**
     * 长按列表项：打开 / 复制 / 置顶 / 修改分类 / 删除
     */
    @Override
    public void onCreateContextMenu(ContextMenu menu, View view, ContextMenuInfo menuInfo) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) menuInfo;
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return;
        }

        Cursor cursor = (Cursor) getListAdapter().getItem(info.position);
        if (cursor == null) {
            return;
        }

        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.list_context_menu, menu);

        menu.setHeaderTitle(cursor.getString(COLUMN_INDEX_TITLE));

        // 根据当前置顶状态显示"置顶"或"取消置顶"
        MenuItem pinItem = menu.findItem(R.id.context_pin);
        if (pinItem != null) {
            int pinIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_PINNED);
            boolean pinned = pinIndex >= 0 && cursor.getInt(pinIndex) == 1;
            pinItem.setTitle(pinned ? R.string.menu_unpin : R.string.menu_pin);
        }

        Intent intent = new Intent(null, Uri.withAppendedPath(getIntent().getData(),
                                        Integer.toString((int) info.id) ));
        intent.addCategory(Intent.CATEGORY_ALTERNATIVE);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        menu.addIntentOptions(Menu.CATEGORY_ALTERNATIVE, 0, 0,
                new ComponentName(this, NotesList.class), null, intent, 0, null);
    }

    @Override
    public boolean onContextItemSelected(MenuItem item) {
        AdapterView.AdapterContextMenuInfo info;
        try {
            info = (AdapterView.AdapterContextMenuInfo) item.getMenuInfo();
        } catch (ClassCastException e) {
            Log.e(TAG, "bad menuInfo", e);
            return false;
        }

        Uri noteUri = ContentUris.withAppendedId(getIntent().getData(), info.id);
        int id = item.getItemId();

        if (id == R.id.context_open) {
            startActivity(new Intent(Intent.ACTION_EDIT, noteUri));
            return true;
        } else if (id == R.id.context_copy) {
            ClipboardManager clipboard = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard != null) {
                clipboard.setPrimaryClip(ClipData.newUri(
                        getContentResolver(), "Note", noteUri));
            }
            return true;
        } else if (id == R.id.context_pin) {
            // 扩展：置顶 / 取消置顶（原地更新，不删除笔记）
            Cursor cursor = (Cursor) getListAdapter().getItem(info.position);
            int pinIndex = cursor.getColumnIndex(NotePad.Notes.COLUMN_NAME_PINNED);
            int current = (pinIndex >= 0) ? cursor.getInt(pinIndex) : 0;
            ContentValues values = new ContentValues();
            values.put(NotePad.Notes.COLUMN_NAME_PINNED, current == 1 ? 0 : 1);
            getContentResolver().update(noteUri, values, null, null);
            refreshList();
            return true;
        } else if (id == R.id.context_category) {
            // 扩展：长按直接修改分类
            showCategoryDialog(noteUri);
            return true;
        } else if (id == R.id.context_delete) {
            getContentResolver().delete(noteUri, null, null);
            refreshList();
            return true;
        }
        return super.onContextItemSelected(item);
    }

    /** 弹出分类选择对话框，选中后原地更新该笔记的分类 */
    private void showCategoryDialog(final Uri noteUri) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.dialog_category_title)
                .setItems(NoteCategory.ITEMS, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String category = NoteCategory.ITEMS[which];
                        ContentValues values = new ContentValues();
                        values.put(NotePad.Notes.COLUMN_NAME_CATEGORY, category);
                        getContentResolver().update(noteUri, values, null, null);
                        refreshList();
                        Toast.makeText(NotesList.this,
                                getString(R.string.toast_category_set, category),
                                Toast.LENGTH_SHORT).show();
                    }
                })
                .show();
    }

    /**
     * 点击列表项：打开编辑页
     */
    @Override
    protected void onListItemClick(ListView l, View v, int position, long id) {
        Uri uri = ContentUris.withAppendedId(getIntent().getData(), id);
        String action = getIntent().getAction();

        if (Intent.ACTION_PICK.equals(action) || Intent.ACTION_GET_CONTENT.equals(action)) {
            setResult(RESULT_OK, new Intent().setData(uri));
        } else {
            startActivity(new Intent(Intent.ACTION_EDIT, uri));
        }
    }
}
