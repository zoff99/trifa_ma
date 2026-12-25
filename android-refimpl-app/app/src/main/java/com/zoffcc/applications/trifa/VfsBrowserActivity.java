/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

import android.app.ProgressDialog;
import android.content.ActivityNotFoundException;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.view.Menu;
import android.view.MenuItem;
import android.util.Log;
import android.view.View;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.l4digital.fastscroll.FastScrollRecyclerView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

import info.guardianproject.iocipher.VirtualFileSystem;

/**
 * Browser of the encrypted storage (VFS).
 *
 * Tab "Folders": the folders and files, sortable by name, size or date.
 * Tab "Largest 200": the 200 largest files of the whole storage.
 *
 * The VFS can hold many GB and thousands of files, so nothing is read on
 * the main thread: the folder is read by VfsDirLoader and the totals and the
 * largest files by VfsScanner. Both report progress and can be cancelled.
 */
public class VfsBrowserActivity extends AppCompatActivity
{
    private static final String ROOT_PATH = "/";

    // the export folder is remembered under this key
    private static final String EXPORT_PREFS_KEY = "vfs_browser_export_dir";
    private static final int EXPORT_REQUEST_CODE = 8020;
    // the compact storage screen answers with this request code
    private static final String TAG = "trifa.VfsBrowserAct";
    private static final int COMPACT_REQUEST_CODE = 8021;

    // the list is filtered this long after the last typed letter
    private static final long SEARCH_DELAY_MS = 250L;
    // "search all folders" is offered from this many letters
    private static final int SEARCH_ALL_MIN_CHARS = 2;

    private static final int TAB_FOLDERS = 0;
    private static final int TAB_LARGEST = 1;

    // ids of the entries in the popup menus
    private static final int MENU_ID_SORT_NAME = 1;
    private static final int MENU_ID_SORT_SIZE = 2;
    private static final int MENU_ID_SORT_DATE = 3;
    private static final int MENU_ID_RESCAN = 10;
    private static final int MENU_ID_COMPACT = 11;
    private static final int MENU_ID_SQL = 12;

    // the SQL box starts with this statement
    private static final String SQL_DEFAULT_STATEMENT = "ANALYZE";

    // shows the "compact storage" menu entry. compact (VACUUM) used to run
    // out of memory on a big storage and kill the app. VfsCompactor now keeps
    // the temp copy in a file and checks the free space first.
    // set this to false to hide the entry again.
    private static final boolean COMPACT_MENU_ENABLED = true;

    // the "run SQL" menu entry is not shown at all for now.
    // set this to true to show and use it again.
    private static final boolean SQL_MENU_ENABLED = false;

    // views
    private TextView total_text;
    private TextView total_files_text;
    private TextView scan_text;
    private android.widget.LinearLayout type_bar;
    private TextView tab_folders;
    private TextView tab_largest;
    private TextView path_text;
    private View status_row;
    private TextView status_text;
    private TextView empty_text;
    private FastScrollRecyclerView list_view;
    private VfsBrowserAdapter adapter;
    private View select_bar;
    private TextView select_count_text;
    private View search_row;
    private EditText search_edit;
    private TextView search_all_link;

    // state
    // selected files (path -> entry), in the order they were selected
    private final LinkedHashMap<String, VfsEntry> selected_entries = new LinkedHashMap<>();
    private int current_tab = TAB_FOLDERS;
    private String current_dir = ROOT_PATH;
    // where a folder row was in the list when it was opened: folder path -> pixels from the
    // top of the list. "back" scrolls this row to the same place again
    private final HashMap<String, Integer> opened_dir_row_tops = new HashMap<>();
    // the row to scroll to when the folder is loaded, or null to start at the top
    private String scroll_to_path = null;
    private List<VfsEntry> folder_entries = new ArrayList<>();
    private VfsScanner.Snapshot scan_snapshot = null;

    // sorting of the two lists (the folder list starts by name, the largest list by size)
    private int folder_sort_by = VfsSort.BY_NAME;
    private boolean folder_sort_ascending = true;
    private int largest_sort_by = VfsSort.BY_SIZE;
    private boolean largest_sort_ascending = false;

    private VfsDirLoader dir_loader = null;
    private boolean dir_loading = false;
    private String dir_loading_text = "";
    private VfsScanner scanner = null;
    private boolean scanning = false;
    private VfsDeleter deleter = null;
    private ProgressDialog delete_dialog = null;
    private DocumentExporter file_exporter = null;

    // search: the typed text filters the shown list, "search all folders"
    // reads every folder in the background
    private String search_query = "";
    private boolean ignore_search_text_change = false;
    private final Handler search_handler = new Handler(Looper.getMainLooper());
    private VfsSearcher searcher = null;
    // counts the searches; answers of an older search are ignored
    private int search_generation = 0;
    private boolean search_all_mode = false;
    private boolean search_all_running = false;
    private boolean search_all_truncated = false;
    private List<VfsEntry> search_all_results = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState)
    {
        super.onCreate(savedInstanceState);
        if (!is_vfs_mounted())
        {
            // Android can recreate this screen in a new process (for example
            // after a restart of the app). There the files are not open yet,
            // and reading them would crash: just close this screen.
            Log.i(TAG, "onCreate:files are not mounted, closing the file browser");
            if (!PasswordChangeRestart.continue_restart_now(this))
            {
                finish();
            }
            return;
        }
        setContentView(R.layout.activity_vfs_browser);
        // same color as the header of this screen
        HelperStatusBar.set_status_bar_color(this, R.color.main_list_header);

        total_text = findViewById(R.id.vfs_total_text);
        total_files_text = findViewById(R.id.vfs_total_files);
        scan_text = findViewById(R.id.vfs_scan_text);
        type_bar = findViewById(R.id.vfs_type_bar);
        tab_folders = findViewById(R.id.vfs_tab_folders);
        tab_largest = findViewById(R.id.vfs_tab_largest);
        path_text = findViewById(R.id.vfs_path);
        status_row = findViewById(R.id.vfs_status_row);
        status_text = findViewById(R.id.vfs_status_text);
        empty_text = findViewById(R.id.vfs_empty);
        list_view = findViewById(R.id.vfs_list);
        select_bar = findViewById(R.id.vfs_select_bar);
        select_count_text = findViewById(R.id.vfs_select_count);
        search_row = findViewById(R.id.vfs_search_row);
        search_edit = findViewById(R.id.vfs_search_edit);
        // the same text size as the message input box
        TextSizes.apply_search_text_size(search_edit);
        search_all_link = findViewById(R.id.vfs_search_all);

        adapter = new VfsBrowserAdapter(this, selected_entries.keySet(), new VfsBrowserAdapter.Listener()
        {
            @Override
            public void on_entry_click(VfsEntry entry)
            {
                handle_entry_click(entry);
            }

            @Override
            public void on_entry_long_click(VfsEntry entry)
            {
                handle_entry_long_click(entry);
            }
        });
        list_view.setLayoutManager(new LinearLayoutManager(this));
        list_view.setAdapter(adapter);

        setup_click_listeners();

        show_tab(TAB_FOLDERS);
        start_scan_or_use_last_result();
        load_dir(ROOT_PATH);
    }

    /** True only if the encrypted files are open in this process. Never throws. */
    private static boolean is_vfs_mounted()
    {
        try
        {
            // get() also loads the native library of IOCipher
            return VirtualFileSystem.get().isMounted();
        }
        catch (Throwable t)
        {
            t.printStackTrace();
            return false;
        }
    }

    @Override
    protected void onDestroy()
    {
        super.onDestroy();
        // the user left: stop all the background reading
        if (dir_loader != null)
        {
            dir_loader.cancel();
        }
        if (scanner != null)
        {
            scanner.cancel();
        }
        if (deleter != null)
        {
            deleter.cancel();
        }
        if (searcher != null)
        {
            searcher.cancel();
        }
        if (delete_dialog != null)
        {
            delete_dialog.dismiss();
            delete_dialog = null;
        }
    }

    private void setup_click_listeners()
    {
        // The back arrow at the top left always leaves the screen.
        // Only the back key goes up one folder (see handle_back()).
        findViewById(R.id.vfs_back).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                finish();
            }
        });

        tab_folders.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_tab(TAB_FOLDERS);
            }
        });

        tab_largest.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_tab(TAB_LARGEST);
            }
        });

        findViewById(R.id.vfs_sort_btn).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_sort_menu(v);
            }
        });

        findViewById(R.id.vfs_more_btn).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                show_more_menu(v);
            }
        });

        findViewById(R.id.vfs_search_btn).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                open_search();
            }
        });

        findViewById(R.id.vfs_search_close).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                close_search();
            }
        });

        search_all_link.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                start_search_all();
            }
        });

        search_edit.addTextChangedListener(new TextWatcher()
        {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after)
            {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count)
            {
            }

            @Override
            public void afterTextChanged(Editable s)
            {
                if (!ignore_search_text_change)
                {
                    search_text_changed(s.toString());
                }
            }
        });

        findViewById(R.id.vfs_select_close).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                clear_selection();
            }
        });

        findViewById(R.id.vfs_select_all).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                select_all_files();
            }
        });

        findViewById(R.id.vfs_select_delete).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                confirm_delete(new ArrayList<>(selected_entries.values()));
            }
        });

        findViewById(R.id.vfs_status_cancel).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                cancel_current_loading();
            }
        });
    }

    // ------------------------------------------------------------------
    // back button and navigation
    // ------------------------------------------------------------------

    @Override
    public void onBackPressed()
    {
        handle_back();
    }

    private void handle_back()
    {
        if (!selected_entries.isEmpty())
        {
            clear_selection();
        }
        else if (search_row.getVisibility() == View.VISIBLE)
        {
            close_search();
        }
        else if ((current_tab == TAB_FOLDERS) && (!current_dir.equals(ROOT_PATH)))
        {
            go_up_one_dir();
        }
        else
        {
            finish();
        }
    }

    private static String parent_of(String path)
    {
        final int slash = path.lastIndexOf('/');
        if (slash <= 0)
        {
            return ROOT_PATH;
        }
        return path.substring(0, slash);
    }

    /** Back to the folder above. The list is scrolled to the folder that we just left. */
    private void go_up_one_dir()
    {
        final String left_dir = current_dir;
        load_dir(parent_of(left_dir));
        scroll_to_path = left_dir;
    }

    private void remember_row_top(final VfsEntry entry)
    {
        try
        {
            final View row = list_view.getLayoutManager().findViewByPosition(adapter.get_items().indexOf(entry));
            if (row != null)
            {
                opened_dir_row_tops.put(entry.path, row.getTop());
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "remember_row_top:EE:" + e.getMessage());
        }
    }

    /** Finds the row by its path: this also works if the list was sorted or filtered differently before. */
    private void scroll_to_left_dir()
    {
        try
        {
            final String path = scroll_to_path;
            scroll_to_path = null;
            if ((path == null) || (current_tab != TAB_FOLDERS))
            {
                return;
            }

            final Integer saved_top = opened_dir_row_tops.remove(path);
            int row_top = 0;
            if (saved_top != null)
            {
                row_top = saved_top;
            }

            final List<VfsEntry> rows = adapter.get_items();
            for (int i = 0; i < rows.size(); i++)
            {
                if (rows.get(i).path.equals(path))
                {
                    ((LinearLayoutManager) list_view.getLayoutManager()).scrollToPositionWithOffset(i, row_top);
                    return;
                }
            }
        }
        catch (Exception e)
        {
            Log.i(TAG, "scroll_to_left_dir:EE:" + e.getMessage());
        }
    }

    private void handle_entry_click(VfsEntry entry)
    {
        if (!selected_entries.isEmpty())
        {
            // while files are selected, a tap selects or unselects the file
            if (!entry.is_dir)
            {
                toggle_selection(entry);
            }
            return;
        }

        if (entry.is_dir)
        {
            remember_row_top(entry);
            load_dir(entry.path);
        }
        else
        {
            show_file_actions(entry);
        }
    }

    private void handle_entry_long_click(VfsEntry entry)
    {
        // only files can be selected, folders are only for navigation
        if (!entry.is_dir)
        {
            toggle_selection(entry);
        }
    }

    // ------------------------------------------------------------------
    // search
    // ------------------------------------------------------------------

    private void open_search()
    {
        search_row.setVisibility(View.VISIBLE);
        search_edit.requestFocus();
        final InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null)
        {
            imm.showSoftInput(search_edit, InputMethodManager.SHOW_IMPLICIT);
        }
    }

    /**
     * Hide the search, forget the text and show the full list again.
     */
    private void close_search()
    {
        final boolean was_open = (search_row.getVisibility() == View.VISIBLE);
        final boolean had_results = search_all_mode;

        search_handler.removeCallbacksAndMessages(null);
        if (searcher != null)
        {
            searcher.cancel();
        }
        search_generation++;
        search_all_mode = false;
        search_all_running = false;
        search_all_results = new ArrayList<>();
        search_query = "";

        ignore_search_text_change = true;
        search_edit.setText("");
        ignore_search_text_change = false;
        search_row.setVisibility(View.GONE);
        search_all_link.setVisibility(View.GONE);

        if (was_open)
        {
            final InputMethodManager imm = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null)
            {
                imm.hideSoftInputFromWindow(search_edit.getWindowToken(), 0);
            }
            update_path_text();
            apply_current_list();
            update_status_row();
        }
        else if (had_results)
        {
            apply_current_list();
        }
    }

    /**
     * The text changed: filter the shown list a moment after the last letter.
     */
    private void search_text_changed(final String text)
    {
        // a new text ends the search in all folders
        if (search_all_mode)
        {
            if (searcher != null)
            {
                searcher.cancel();
            }
            search_generation++;
            search_all_mode = false;
            search_all_running = false;
            search_all_results = new ArrayList<>();
            update_path_text();
            update_status_row();
        }

        search_handler.removeCallbacksAndMessages(null);
        search_handler.postDelayed(new Runnable()
        {
            @Override
            public void run()
            {
                search_query = text.trim();
                update_search_all_link();
                apply_current_list();
            }
        }, SEARCH_DELAY_MS);
    }

    private void update_search_all_link()
    {
        if ((current_tab == TAB_FOLDERS) && (!search_all_mode) && (search_query.length() >= SEARCH_ALL_MIN_CHARS))
        {
            search_all_link.setText(getString(R.string.vfs_search_all, search_query));
            search_all_link.setVisibility(View.VISIBLE);
        }
        else
        {
            search_all_link.setVisibility(View.GONE);
        }
    }

    /**
     * Look into all folders for the typed text. Can take very long,
     * so it runs in the background, shows the hits so far and can be cancelled.
     */
    private void start_search_all()
    {
        if (search_query.length() < SEARCH_ALL_MIN_CHARS)
        {
            return;
        }
        clear_selection();
        if (searcher != null)
        {
            searcher.cancel();
        }

        final int generation = ++search_generation;
        search_all_mode = true;
        search_all_running = true;
        search_all_truncated = false;
        search_all_results = new ArrayList<>();
        search_all_link.setVisibility(View.GONE);
        path_text.setText(getString(R.string.vfs_search_all_path, search_query));

        searcher = new VfsSearcher(new VfsSearcher.Listener()
        {
            @Override
            public void on_results(List<VfsEntry> results, boolean finished, boolean truncated)
            {
                if ((!search_all_mode) || (generation != search_generation))
                {
                    return;
                }
                search_all_results = results;
                search_all_running = !finished;
                search_all_truncated = truncated;
                apply_current_list();
                update_status_row();
            }
        });
        searcher.start(search_query);
        apply_current_list();
        update_status_row();
    }

    private List<VfsEntry> filter_by_search(List<VfsEntry> source)
    {
        if (search_query.length() == 0)
        {
            return new ArrayList<>(source);
        }
        final String needle = search_query.toLowerCase(Locale.ROOT);
        final List<VfsEntry> out = new ArrayList<>();
        for (VfsEntry entry : source)
        {
            if (entry.display_name.toLowerCase(Locale.ROOT).contains(needle))
            {
                out.add(entry);
            }
        }
        return out;
    }

    // ------------------------------------------------------------------
    // compact the storage
    // ------------------------------------------------------------------

    /**
     * Opens the compact storage screen. It shows the numbers, asks, runs the
     * compact and shows the result. When it worked, the storage is scanned
     * again (see onActivityResult()).
     */
    private void open_compact_screen()
    {
        try
        {
            startActivityForResult(new Intent(this, VfsCompactActivity.class), COMPACT_REQUEST_CODE);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /** After a compact the sizes have changed: scan again. */
    private void rescan_all()
    {
        VfsScanner.invalidate_last_result();
        start_scan();
        load_dir(current_dir);
    }

    // ------------------------------------------------------------------
    // action sheet of one file
    // ------------------------------------------------------------------

    private void show_file_actions(final VfsEntry entry)
    {
        final BottomSheetDialog sheet = new BottomSheetDialog(this);
        final View content = getLayoutInflater().inflate(R.layout.vfs_action_sheet, null);
        sheet.setContentView(content);

        ((TextView) content.findViewById(R.id.vfs_sheet_title)).setText(entry.display_name);
        final String date = VfsFormat.format_date(entry.mtime);
        String meta = VfsFormat.format_size(entry.size);
        if (date.length() > 0)
        {
            meta = meta + " \u2022 " + date;
        }
        ((TextView) content.findViewById(R.id.vfs_sheet_meta)).setText(meta);

        content.findViewById(R.id.vfs_act_view).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                sheet.dismiss();
                view_file(entry);
            }
        });
        content.findViewById(R.id.vfs_act_share).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                sheet.dismiss();
                share_file(entry);
            }
        });
        content.findViewById(R.id.vfs_act_export).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                sheet.dismiss();
                export_file(entry);
            }
        });
        content.findViewById(R.id.vfs_act_delete).setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                sheet.dismiss();
                final List<VfsEntry> one = new ArrayList<>();
                one.add(entry);
                confirm_delete(one);
            }
        });

        sheet.show();
    }

    private static Uri content_uri_for(VfsEntry entry)
    {
        // the content provider of the app reads the file out of the VFS.
        // random token uri, the other app does not see the real path. can be null.
        return IOCipherContentProvider.uri_for_vfs_path(entry.path);
    }

    private void view_file(VfsEntry entry)
    {
        try
        {
            final Uri uri = content_uri_for(entry);
            if (uri == null)
            {
                return;
            }
            final Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, VfsFormat.mime_type_for_name(entry.name));
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        }
        catch (ActivityNotFoundException e)
        {
            Toast.makeText(this, R.string.vfs_no_app_found, Toast.LENGTH_SHORT).show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    private void share_file(VfsEntry entry)
    {
        try
        {
            final Uri uri = content_uri_for(entry);
            if (uri == null)
            {
                return;
            }
            final Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(VfsFormat.mime_type_for_name(entry.name));
            intent.putExtra(Intent.EXTRA_STREAM, uri);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.vfs_share_chooser)));
        }
        catch (ActivityNotFoundException e)
        {
            Toast.makeText(this, R.string.vfs_no_app_found, Toast.LENGTH_SHORT).show();
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    /**
     * Copy the file to the export folder. The folder is asked once and
     * remembered. The copy runs in the background (HelperFileExport).
     */
    private void export_file(VfsEntry entry)
    {
        try
        {
            if (file_exporter == null)
            {
                file_exporter = new DocumentExporter(this, EXPORT_PREFS_KEY, EXPORT_REQUEST_CODE);
            }
            final HelperFileExport.ExportFile file = new HelperFileExport.ExportFile();
            file.vfs_path = entry.path;
            file.file_name = entry.name;
            final List<HelperFileExport.ExportFile> files = new ArrayList<>();
            files.add(file);
            HelperFileExport.export_files(this, file_exporter, files);
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data)
    {
        super.onActivityResult(requestCode, resultCode, data);
        if ((requestCode == EXPORT_REQUEST_CODE) && (file_exporter != null))
        {
            // result of the folder picker
            file_exporter.handleActivityResult(requestCode, resultCode, data);
        }
        else if ((requestCode == COMPACT_REQUEST_CODE) && (resultCode == RESULT_OK))
        {
            // the compact worked
            rescan_all();
        }
    }

    // ------------------------------------------------------------------
    // selection
    // ------------------------------------------------------------------

    private void toggle_selection(VfsEntry entry)
    {
        if (selected_entries.containsKey(entry.path))
        {
            selected_entries.remove(entry.path);
        }
        else
        {
            selected_entries.put(entry.path, entry);
        }
        update_selection_bar();
        adapter.refresh_rows();
    }

    private void select_all_files()
    {
        for (VfsEntry entry : adapter.get_items())
        {
            if (!entry.is_dir)
            {
                selected_entries.put(entry.path, entry);
            }
        }
        update_selection_bar();
        adapter.refresh_rows();
    }

    private void clear_selection()
    {
        if (selected_entries.isEmpty())
        {
            return;
        }
        selected_entries.clear();
        update_selection_bar();
        adapter.refresh_rows();
    }

    private void update_selection_bar()
    {
        if (selected_entries.isEmpty())
        {
            select_bar.setVisibility(View.GONE);
        }
        else
        {
            select_count_text.setText(getString(R.string.vfs_selected_count, selected_entries.size()));
            select_bar.setVisibility(View.VISIBLE);
        }
    }

    // ------------------------------------------------------------------
    // delete
    // ------------------------------------------------------------------

    /**
     * Ask once, then delete the files in the background.
     */
    private void confirm_delete(final List<VfsEntry> entries)
    {
        if (entries.isEmpty())
        {
            return;
        }

        // the same text for 1 or many files: no count, no size
        new AlertDialog.Builder(this).
                setMessage(R.string.vfs_confirm_delete).
                setNegativeButton(R.string.vfs_cancel, null).
                setPositiveButton(R.string.vfs_delete, new DialogInterface.OnClickListener()
                {
                    @Override
                    public void onClick(DialogInterface dialog, int which)
                    {
                        run_delete(entries);
                    }
                }).
                show();
    }

    private void run_delete(final List<VfsEntry> entries)
    {
        final int total = entries.size();
        final List<String> paths = new ArrayList<>();
        for (VfsEntry entry : entries)
        {
            paths.add(entry.path);
        }

        delete_dialog = new ProgressDialog(this);
        delete_dialog.setProgressStyle(ProgressDialog.STYLE_HORIZONTAL);
        delete_dialog.setMessage(getString(R.string.vfs_deleting));
        delete_dialog.setMax(total);
        delete_dialog.setCancelable(false);
        delete_dialog.setButton(DialogInterface.BUTTON_NEGATIVE, getString(R.string.vfs_cancel), new DialogInterface.OnClickListener()
        {
            @Override
            public void onClick(DialogInterface dialog, int which)
            {
                if (deleter != null)
                {
                    deleter.cancel();
                }
            }
        });
        delete_dialog.show();

        deleter = new VfsDeleter(new VfsDeleter.Listener()
        {
            @Override
            public void on_progress(int done, int total_files)
            {
                if (delete_dialog != null)
                {
                    delete_dialog.setProgress(done);
                }
            }

            @Override
            public void on_finished(List<String> deleted_paths, int failed, boolean cancelled)
            {
                finish_delete(entries, deleted_paths);
            }
        });
        deleter.start(paths);
    }

    private void finish_delete(List<VfsEntry> requested, List<String> deleted_paths)
    {
        try
        {
            if (delete_dialog != null)
            {
                delete_dialog.dismiss();
                delete_dialog = null;
            }

            // take the deleted files out of the lists and the numbers
            for (VfsEntry entry : requested)
            {
                if (!deleted_paths.contains(entry.path))
                {
                    continue;
                }
                // the file can be in the folder list and in the largest list
                for (int i = 0; i < folder_entries.size(); i++)
                {
                    if (folder_entries.get(i).path.equals(entry.path))
                    {
                        folder_entries.remove(i);
                        break;
                    }
                }
                if (scan_snapshot != null)
                {
                    scan_snapshot.remove_file(entry.path, entry.size, entry.kind);
                }
            }

            selected_entries.clear();
            update_selection_bar();
            show_summary(scan_snapshot);
            apply_current_list();

            final int not_deleted = requested.size() - deleted_paths.size();
            if (not_deleted == 0)
            {
                Toast.makeText(this, getString(R.string.vfs_delete_done, deleted_paths.size()), Toast.LENGTH_SHORT).show();
            }
            else
            {
                Toast.makeText(this, getString(R.string.vfs_delete_done_partial, deleted_paths.size(), not_deleted),
                               Toast.LENGTH_LONG).show();
            }

            // a scan that was running may still count the deleted files
            if (scanning)
            {
                start_scan();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
        }
    }

    // ------------------------------------------------------------------
    // tabs
    // ------------------------------------------------------------------

    private void show_tab(int tab)
    {
        clear_selection();
        close_search();
        current_tab = tab;
        tab_folders.setSelected(tab == TAB_FOLDERS);
        tab_largest.setSelected(tab == TAB_LARGEST);

        final int active = ContextCompat.getColor(this, R.color.main_list_accent);
        final int inactive = ContextCompat.getColor(this, R.color.main_list_metadata);
        if (tab == TAB_FOLDERS)
        {
            tab_folders.setTextColor(active);
            tab_largest.setTextColor(inactive);
        }
        else
        {
            tab_folders.setTextColor(inactive);
            tab_largest.setTextColor(active);
        }

        update_path_text();
        apply_current_list();
        update_status_row();
    }

    private void update_path_text()
    {
        if (current_tab == TAB_FOLDERS)
        {
            path_text.setText(readable_path(current_dir));
        }
        else
        {
            path_text.setText(R.string.vfs_largest_path);
        }
    }

    /**
     * The path with friend names instead of the long public keys.
     */
    private static String readable_path(String path)
    {
        if (path.equals(ROOT_PATH))
        {
            return ROOT_PATH;
        }
        final StringBuilder out = new StringBuilder();
        for (String segment : path.split("/"))
        {
            if (segment.length() > 0)
            {
                out.append('/').append(VfsNames.display_name_for_dir(segment));
            }
        }
        return out.toString();
    }

    // ------------------------------------------------------------------
    // folder list
    // ------------------------------------------------------------------

    private void load_dir(String path)
    {
        clear_selection();
        close_search();
        if (dir_loader != null)
        {
            dir_loader.cancel();
        }

        current_dir = path;
        scroll_to_path = null;
        folder_entries = new ArrayList<>();
        dir_loading = true;
        dir_loading_text = getString(R.string.vfs_loading_dir_start);

        update_path_text();
        apply_current_list();
        update_status_row();

        dir_loader = new VfsDirLoader(new VfsDirLoader.Listener()
        {
            @Override
            public void on_progress(int done, int total)
            {
                dir_loading_text = getString(R.string.vfs_loading_dir, done, total);
                update_status_row();
            }

            @Override
            public void on_loaded(String dir_path, List<VfsEntry> entries)
            {
                dir_loading = false;
                folder_entries = entries;
                apply_current_list();
                scroll_to_left_dir();
                update_status_row();
            }

            @Override
            public void on_error(String dir_path)
            {
                dir_loading = false;
                folder_entries = new ArrayList<>();
                apply_current_list();
                update_status_row();
                empty_text.setText(R.string.vfs_dir_error);
            }
        });
        dir_loader.start(path);
    }

    // ------------------------------------------------------------------
    // storage scan (total size, file types, largest files)
    // ------------------------------------------------------------------

    private void start_scan_or_use_last_result()
    {
        final VfsScanner.Snapshot last = VfsScanner.get_last_result();
        if (last != null)
        {
            scan_snapshot = last;
            scanning = false;
            show_summary(last);
            return;
        }
        start_scan();
    }

    private void start_scan()
    {
        if (scanner != null)
        {
            scanner.cancel();
        }
        scan_snapshot = null;
        scanning = true;
        scanner = new VfsScanner(new VfsScanner.Listener()
        {
            @Override
            public void on_snapshot(VfsScanner.Snapshot snapshot)
            {
                scan_snapshot = snapshot;
                scanning = !snapshot.finished;
                show_summary(snapshot);
                if (current_tab == TAB_LARGEST)
                {
                    apply_current_list();
                }
                update_status_row();
            }
        });
        scanner.start();
        show_summary(null);
        update_status_row();
    }

    private void show_summary(VfsScanner.Snapshot snapshot)
    {
        if (snapshot == null)
        {
            total_text.setText(R.string.vfs_total_unknown);
            total_files_text.setText("");
            type_bar.removeAllViews();
            scan_text.setText(R.string.vfs_scan_start);
            scan_text.setVisibility(View.VISIBLE);
            return;
        }

        total_text.setText(VfsFormat.format_size(snapshot.total_bytes));
        total_files_text.setText(getString(R.string.vfs_total_files, snapshot.file_count));
        show_type_bar(snapshot);

        if (snapshot.finished && snapshot.cancelled)
        {
            scan_text.setText(R.string.vfs_scan_partial);
            scan_text.setVisibility(View.VISIBLE);
        }
        else if (!snapshot.finished)
        {
            scan_text.setText(getString(R.string.vfs_scan_running, snapshot.file_count));
            scan_text.setVisibility(View.VISIBLE);
        }
        else
        {
            scan_text.setVisibility(View.GONE);
        }
    }

    private void show_type_bar(VfsScanner.Snapshot snapshot)
    {
        type_bar.removeAllViews();
        if (snapshot.total_bytes <= 0L)
        {
            return;
        }

        final int[] kinds = {VfsEntry.KIND_VIDEO, VfsEntry.KIND_IMAGE, VfsEntry.KIND_AUDIO, VfsEntry.KIND_DOC, VfsEntry.KIND_OTHER};
        final int gap_px = (int) (2f * getResources().getDisplayMetrics().density);

        for (int kind : kinds)
        {
            final long bytes = snapshot.bytes_per_kind[kind];
            if (bytes <= 0L)
            {
                continue;
            }
            final View segment = new View(this);
            segment.setBackgroundColor(VfsBrowserAdapter.kind_color(this, kind));
            final android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(0,
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT, (float) bytes);
            lp.setMarginEnd(gap_px);
            type_bar.addView(segment, lp);
        }
    }

    // ------------------------------------------------------------------
    // which list is shown
    // ------------------------------------------------------------------

    private void apply_current_list()
    {
        empty_text.setText(R.string.vfs_empty);

        final List<VfsEntry> shown;
        if (search_all_mode)
        {
            shown = new ArrayList<>(search_all_results);
            VfsSort.sort(shown, folder_sort_by, folder_sort_ascending, false);
            adapter.set_items(shown, true, false, folder_sort_by);
        }
        else if (current_tab == TAB_FOLDERS)
        {
            shown = filter_by_search(folder_entries);
            VfsSort.sort(shown, folder_sort_by, folder_sort_ascending, true);
            adapter.set_items(shown, false, false, folder_sort_by);
        }
        else
        {
            if (scan_snapshot != null)
            {
                shown = filter_by_search(scan_snapshot.largest);
            }
            else
            {
                shown = new ArrayList<>();
            }
            VfsSort.sort(shown, largest_sort_by, largest_sort_ascending, false);
            adapter.set_items(shown, true, true, largest_sort_by);
        }

        final boolean still_loading;
        if (search_all_mode)
        {
            still_loading = search_all_running;
        }
        else
        {
            still_loading = (current_tab == TAB_FOLDERS) ? dir_loading : scanning;
        }
        if (shown.isEmpty() && (!still_loading))
        {
            if (search_query.length() > 0)
            {
                empty_text.setText(R.string.vfs_nothing_found);
            }
            empty_text.setVisibility(View.VISIBLE);
        }
        else
        {
            empty_text.setVisibility(View.GONE);
        }
    }

    private void update_status_row()
    {
        if (search_all_mode && search_all_running)
        {
            status_text.setText(getString(R.string.vfs_searching, search_all_results.size()));
            status_row.setVisibility(View.VISIBLE);
        }
        else if (search_all_mode && search_all_truncated)
        {
            status_text.setText(getString(R.string.vfs_search_stopped, search_all_results.size()));
            status_row.setVisibility(View.VISIBLE);
        }
        else if (search_all_mode)
        {
            status_row.setVisibility(View.GONE);
        }
        else if ((current_tab == TAB_FOLDERS) && dir_loading)
        {
            status_text.setText(dir_loading_text);
            status_row.setVisibility(View.VISIBLE);
        }
        else if ((current_tab == TAB_LARGEST) && scanning)
        {
            status_text.setText(R.string.vfs_largest_scanning);
            status_row.setVisibility(View.VISIBLE);
        }
        else
        {
            status_row.setVisibility(View.GONE);
        }
    }

    private void cancel_current_loading()
    {
        if (search_all_mode)
        {
            if (searcher != null)
            {
                searcher.cancel();
            }
        }
        else if (current_tab == TAB_LARGEST)
        {
            if (scanner != null)
            {
                scanner.cancel();
            }
        }
        else if (!current_dir.equals(ROOT_PATH))
        {
            // stop reading this folder and go back to the one above
            go_up_one_dir();
        }
    }

    // ------------------------------------------------------------------
    // popup menus
    // ------------------------------------------------------------------

    private void show_sort_menu(View anchor)
    {
        final PopupMenu menu = new PopupMenu(this, anchor);
        final int by = (current_tab == TAB_FOLDERS) ? folder_sort_by : largest_sort_by;
        final boolean ascending = (current_tab == TAB_FOLDERS) ? folder_sort_ascending : largest_sort_ascending;

        add_sort_item(menu, MENU_ID_SORT_NAME, R.string.vfs_sort_name, by == VfsSort.BY_NAME, ascending);
        add_sort_item(menu, MENU_ID_SORT_SIZE, R.string.vfs_sort_size, by == VfsSort.BY_SIZE, ascending);
        add_sort_item(menu, MENU_ID_SORT_DATE, R.string.vfs_sort_date, by == VfsSort.BY_DATE, ascending);

        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener()
        {
            @Override
            public boolean onMenuItemClick(MenuItem item)
            {
                final int id = item.getItemId();
                if (id == MENU_ID_SORT_NAME)
                {
                    choose_sort(VfsSort.BY_NAME);
                }
                else if (id == MENU_ID_SORT_SIZE)
                {
                    choose_sort(VfsSort.BY_SIZE);
                }
                else if (id == MENU_ID_SORT_DATE)
                {
                    choose_sort(VfsSort.BY_DATE);
                }
                return true;
            }
        });
        menu.show();
    }

    private void add_sort_item(PopupMenu menu, int id, int title_res, boolean is_current, boolean ascending)
    {
        String title = getString(title_res);
        if (is_current)
        {
            if (ascending)
            {
                title = title + " \u25B2";
            }
            else
            {
                title = title + " \u25BC";
            }
        }
        menu.getMenu().add(Menu.NONE, id, Menu.NONE, title);
    }

    /**
     * Same sort again: reverse the order. A new sort starts with its
     * natural order (name A-Z, size and date biggest / newest first).
     */
    private void choose_sort(int by)
    {
        if (current_tab == TAB_FOLDERS)
        {
            if (folder_sort_by == by)
            {
                folder_sort_ascending = !folder_sort_ascending;
            }
            else
            {
                folder_sort_by = by;
                folder_sort_ascending = (by == VfsSort.BY_NAME);
            }
        }
        else
        {
            if (largest_sort_by == by)
            {
                largest_sort_ascending = !largest_sort_ascending;
            }
            else
            {
                largest_sort_by = by;
                largest_sort_ascending = (by == VfsSort.BY_NAME);
            }
        }
        apply_current_list();
    }

    /**
     * Bottom sheet where a SQL statement can be typed and run on the database
     * of the storage, for example "ANALYZE". The result is shown in the
     * sheet, which stays open after "Run".
     */
    private void show_sql_dialog()
    {
        final View content = getLayoutInflater().inflate(R.layout.vfs_sql_dialog, null);
        final EditText sql_input = content.findViewById(R.id.vfs_sql_input);
        final TextView sql_status = content.findViewById(R.id.vfs_sql_status);
        final TextView sql_result = content.findViewById(R.id.vfs_sql_result);
        sql_input.setText(SQL_DEFAULT_STATEMENT);

        final View buttons = getLayoutInflater().inflate(R.layout.sheet_two_buttons, null);
        final TextView close_button = buttons.findViewById(R.id.sheet_button_secondary);
        final Button run_button = buttons.findViewById(R.id.sheet_button_primary);
        close_button.setText(R.string.vfs_sql_close);
        run_button.setText(R.string.vfs_sql_run);

        final TrifaSheet sheet = TrifaSheet.create(this, getString(R.string.vfs_sql_title), null);
        sheet.view(content);
        sheet.view(buttons);
        sheet.expanded();
        sheet.show();

        close_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                sheet.dialog().dismiss();
            }
        });
        // "Run" does not close the sheet: the result is shown below the input
        run_button.setOnClickListener(new View.OnClickListener()
        {
            @Override
            public void onClick(View v)
            {
                final String sql = sql_input.getText().toString().trim();
                if (sql.length() == 0)
                {
                    Toast.makeText(VfsBrowserActivity.this, R.string.vfs_sql_empty, Toast.LENGTH_SHORT).show();
                    return;
                }
                if (VfsSqlRunner.is_running())
                {
                    Toast.makeText(VfsBrowserActivity.this, R.string.vfs_sql_busy, Toast.LENGTH_SHORT).show();
                    return;
                }

                sql_status.setText(R.string.vfs_sql_running);
                sql_result.setText("");
                VfsSqlRunner.start(sql, new VfsSqlRunner.Listener()
                {
                    @Override
                    public void on_finished(boolean success, String text, long elapsed_ms)
                    {
                        // the dialog may be gone already, the views are still safe to change
                        if (!success)
                        {
                            sql_status.setText(getString(R.string.vfs_sql_failed, elapsed_ms));
                        }
                        else if (text.length() == 0)
                        {
                            sql_status.setText(getString(R.string.vfs_sql_done_no_rows, elapsed_ms));
                        }
                        else
                        {
                            sql_status.setText(getString(R.string.vfs_sql_done, elapsed_ms));
                        }
                        sql_result.setText(text);
                    }
                });
            }
        });
    }

    private void show_more_menu(View anchor)
    {
        final PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(Menu.NONE, MENU_ID_RESCAN, Menu.NONE, R.string.vfs_menu_rescan);
        if (COMPACT_MENU_ENABLED)
        {
            menu.getMenu().add(Menu.NONE, MENU_ID_COMPACT, Menu.NONE, R.string.vfs_menu_compact);
        }
        if (SQL_MENU_ENABLED)
        {
            menu.getMenu().add(Menu.NONE, MENU_ID_SQL, Menu.NONE, R.string.vfs_menu_sql);
        }
        menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener()
        {
            @Override
            public boolean onMenuItemClick(MenuItem item)
            {
                if (item.getItemId() == MENU_ID_RESCAN)
                {
                    rescan_all();
                }
                else if ((item.getItemId() == MENU_ID_COMPACT) && (COMPACT_MENU_ENABLED))
                {
                    open_compact_screen();
                }
                else if ((item.getItemId() == MENU_ID_SQL) && (SQL_MENU_ENABLED))
                {
                    show_sql_dialog();
                }
                return true;
            }
        });
        menu.show();
    }
}
