/*
 * @Copyright 2018-2026 HardBackNutter
 * @License GNU General Public License
 *
 * This file is part of NeverTooManyBooks.
 *
 * NeverTooManyBooks is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * NeverTooManyBooks is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with NeverTooManyBooks. If not, see <http://www.gnu.org/licenses/>.
 */
package com.hardbacknutter.nevertoomanybooks.sync;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.net.ConnectException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.BaseFragment;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.activityresultcontracts.GithubIntentFactory;
import com.hardbacknutter.nevertoomanybooks.core.parsers.ISODateParser;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.nevertoomanybooks.core.widgets.adapters.ExtArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.core.widgets.datepicker.DatePickerListener;
import com.hardbacknutter.nevertoomanybooks.core.widgets.datepicker.SingleDatePicker;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookshelfDao;
import com.hardbacknutter.nevertoomanybooks.databinding.FragmentSyncImportBinding;
import com.hardbacknutter.nevertoomanybooks.dialogs.ErrorDialog;
import com.hardbacknutter.nevertoomanybooks.dialogs.InfoPopup;
import com.hardbacknutter.nevertoomanybooks.entities.Bookshelf;
import com.hardbacknutter.nevertoomanybooks.entities.EntityArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.io.DataReader;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreSyncReaderMetaData;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreSyncServer;
import com.hardbacknutter.nevertoomanybooks.tasks.ProgressDelegate;
import com.hardbacknutter.nevertoomanybooks.utils.dates.DateUtils;
import com.hardbacknutter.util.insets.InsetsListenerBuilder;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public class SyncReaderFragment
        extends BaseFragment {

    /** Fragment/Log tag. */
    public static final String TAG = "SyncReaderFragment";

    /** dummy key for the date picker. */
    private static final String SYNC_DATE = "sd";

    private final OnBackPressedCallback backPressedCallback =
            new OnBackPressedCallback(true) {
                @Override
                public void handleOnBackPressed() {
                    // No result, just quit
                    //noinspection DataFlowIssue
                    getActivity().finish();
                }
            };

    /** MUST keep a strong reference. */
    private final DatePickerListener onSyncDateSet = this::onSyncDateSet;
    /** The ViewModel. */
    private SyncReaderViewModel vm;

    /** View Binding. */
    private FragmentSyncImportBinding vb;

    private SingleDatePicker syncDatePicker;

    @Nullable
    private ProgressDelegate progressDelegate;

    /**
     * Constructor.
     *
     * @param syncServerId to use
     *
     * @return instance
     */
    @NonNull
    public static Fragment create(@NonNull final SyncServerId syncServerId) {
        final Fragment fragment = new SyncReaderFragment();
        final SyncServerInput args = new SyncServerInput(syncServerId);
        fragment.setArguments(args.toBundle());
        return fragment;
    }

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        //noinspection DataFlowIssue
        vm = new ViewModelProvider(getActivity()).get(SyncReaderViewModel.class);
        vm.init(requireContext(), SyncServerInput.fromBundle(requireArguments()));
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        vb = FragmentSyncImportBinding.inflate(inflater, container, false);
        return vb.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull final View view,
                              @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsListenerBuilder.fragmentRootView(view);

        //noinspection DataFlowIssue
        getActivity().getOnBackPressedDispatcher()
                     .addCallback(getViewLifecycleOwner(), backPressedCallback);

        final Toolbar toolbar = getToolbar();
        //noinspection DataFlowIssue
        toolbar.setTitle(vm.getSyncServer().getLabel(getContext()));

        toolbar.addMenuProvider(new ToolbarMenuProvider(), getViewLifecycleOwner());

        vm.onReadMetaDataFinished()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataFinished);
        vm.onReadMetaDataCancelled()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataCancelled);
        vm.onReadMetaDataFailure()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataFailure);

        vm.onReadDataFinished().observe(getViewLifecycleOwner(), this::onReadDataFinished);
        vm.onReadDataCancelled().observe(getViewLifecycleOwner(), this::onReadDataCancelled);
        vm.onReadDataFailure().observe(getViewLifecycleOwner(), this::onReadDataFailure);

        vm.onProgress().observe(getViewLifecycleOwner(), this::onProgress);

        vb.cbxBooks.setOnCheckedChangeListener((buttonView, isChecked) -> {
            vm.setRecordType(isChecked, RecordType.Books);
            vb.rbImportNewOnly.setEnabled(isChecked);
            vb.rbImportAll.setEnabled(isChecked);
            vb.rbImportNewAndUpdated.setEnabled(isChecked);
        });
        vb.cbxCovers.setOnCheckedChangeListener((buttonView, isChecked) -> vm
                .setRecordType(isChecked, RecordType.Cover));

        vb.infImportNewOnly.setOnClickListener(InfoPopup::show);
        vb.infImportNewAndUpdated.setOnClickListener(InfoPopup::show);

        vb.rbgBooks.setOnCheckedChangeListener((group, checkedId) -> {
            if (checkedId == vb.rbImportNewOnly.getId()) {
                vm.setUpdateOption(DataReader.Updates.Skip);
            } else if (checkedId == vb.rbImportNewAndUpdated.getId()) {
                vm.setUpdateOption(DataReader.Updates.OnlyNewer);
            } else if (checkedId == vb.rbImportAll.getId()) {
                vm.setUpdateOption(DataReader.Updates.Overwrite);
            }

            updateSyncDateVisibility();
        });

        syncDatePicker = new SingleDatePicker(getChildFragmentManager(),
                                              R.string.lbl_sync_date,
                                              SYNC_DATE);

        vb.syncDate.setOnClickListener(v -> syncDatePicker.launch(
                vm.getSyncDate(), onSyncDateSet));

        final FloatingActionButton fab = getFab();
        fab.setImageResource(R.drawable.download_24px);
        // GONE here; will be made visible in showOptions() together with the full UI.
        fab.setVisibility(View.GONE);
        fab.setOnClickListener(v -> readData());

        // If the user rotated the screen while the task was already started,
        // we won't show the options... this simplifies things a little.
        if (!vm.isRunning()) {
            // The task is NOT yet running.
            showOptions();
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        syncDatePicker.onResume(onSyncDateSet);
    }

    /**
     * Update the screen with specific options and values.
     */
    private void showOptions() {

        final Optional<SyncReaderMetaData> metaData = vm.getMetaData();
        if (metaData.isPresent()) {
            showMetaData(metaData.get());
        } else {
            readMetaData();
            // Hide the section until we receive the data from the server
            showMetaData(null);
        }

        final Set<RecordType> recordTypes = vm.getRecordTypes();
        vb.cbxBooks.setEnabled(false);
        vb.cbxBooks.setChecked(recordTypes.contains(RecordType.Books));
        vb.cbxCovers.setChecked(recordTypes.contains(RecordType.Cover));

        final DataReader.Updates updateOption = vm.getUpdateOption();
        vb.rbImportNewOnly.setChecked(updateOption == DataReader.Updates.Skip);
        vb.rbImportAll.setChecked(updateOption == DataReader.Updates.Overwrite);
        vb.rbImportNewAndUpdated.setChecked(updateOption == DataReader.Updates.OnlyNewer);

        final boolean hasLastUpdateDateField = vm.getSyncServer().hasLastUpdateDateField();
        vb.rbImportNewAndUpdated.setEnabled(hasLastUpdateDateField);
        vb.infImportNewAndUpdated.setEnabled(hasLastUpdateDateField);

        updateSyncDateVisibility();

        final FloatingActionButton fab = getFab();
        fab.setVisibility(View.VISIBLE);
        fab.setEnabled(true);
        vb.getRoot().setVisibility(View.VISIBLE);
    }

    private void readMetaData() {
        // There will be no progress messages as reading the data itself is very fast, but
        // connection can take a long time, so bring up the progress dialog now
        if (progressDelegate == null) {
            progressDelegate = new ProgressDelegate(getProgressFrame())
                    .setTitle(R.string.progress_msg_connecting)
                    .setPreventSleep(true)
                    .setIndeterminate(true)
                    .setOnCancelListener(v -> vm.cancelTask(R.id.TASK_ID_READ_META_DATA));
        }
        progressDelegate.show();
        vm.readMetaData();
    }

    private void onReadMetaDataFinished(
            @NonNull final LiveDataEvent<Optional<SyncReaderMetaData>> message) {

        closeProgressDialog();

        message.process(optMetaData -> optMetaData.ifPresent(this::showMetaData));
    }

    @SuppressWarnings("WeakerAccess")
    protected void onReadMetaDataCancelled(
            @NonNull final LiveDataEvent<Optional<SyncReaderMetaData>> message) {

        closeProgressDialog();

        message.process(ignored -> showMessageAndFinishActivity(getString(R.string.cancelled)));
    }

    private void onReadMetaDataFailure(@NonNull final LiveDataEvent<Throwable> message) {
        closeProgressDialog();

        message.process(e -> {
            final String msg;
            if (e instanceof ConnectException) {
                // The server is not running or otherwise not available.
                // For simplicity, we just say there was a timeout..
                msg = getString(R.string.httpErrorTimeout);
            } else {
                msg = getString(R.string.unknown);
            }
            final Context context = getContext();
            //noinspection DataFlowIssue
            ErrorDialog.show(context, TAG, e,
                             vm.getSyncServer().getLabel(context), msg,
                             (d, w) -> getActivity().finish());
        });
    }

    /**
     * Display the name of the server + any valid data we can get from it.
     *
     * @param metaData as read from the import source (sync server)
     */
    private void showMetaData(@Nullable final SyncReaderMetaData metaData) {
        if (metaData == null) {
            vb.groupArchiveContent.setVisibility(View.GONE);
            vb.groupCalibre.setVisibility(View.GONE);
        } else {
            switch (vm.getSyncServer().getId()) {
                case Calibre: {
                    vb.groupArchiveContent.setVisibility(View.VISIBLE);
                    vb.groupCalibre.setVisibility(View.VISIBLE);
                    showCalibreMetaData((CalibreSyncReaderMetaData) metaData);
                    break;
                }
                case StripInfo:
                default: {
                    vb.groupArchiveContent.setVisibility(View.GONE);
                    vb.groupCalibre.setVisibility(View.GONE);
                    break;
                }
            }
        }
    }

    private void showCalibreMetaData(@NonNull final CalibreSyncReaderMetaData metaData) {

        if (metaData.getPluginInfo().isInstalled()) {
            vb.errCalibrePluginNotInstalled.setVisibility(View.GONE);
        } else {
            final String msg =
                    getString(R.string.a_space_b,
                              getString(R.string.warning_calibre_plugin_not_installed),
                              getString(R.string.info_select_help_for_more_info));
            vb.errCalibrePluginNotInstalled.setText(msg);
            vb.errCalibrePluginNotInstalled.setVisibility(View.VISIBLE);
        }

        final List<CalibreLibrary> libraries = metaData.getAllLibraries();

        if (libraries.size() == 1) {
            // shortcut...
            onCalibreLibrarySelected(libraries.get(0));

        } else {
            //noinspection DataFlowIssue
            final ExtArrayAdapter<CalibreLibrary> adapter =
                    new EntityArrayAdapter<>(getContext(), libraries);

            vb.calibreLibrary.setAdapter(adapter);
            vb.calibreLibrary.setOnItemClickListener(
                    (av, v, position, id) -> onCalibreLibrarySelected(libraries.get(position)));

            // First check for the one we WANT
            onCalibreLibrarySelected(getSelectedLibrary(metaData));
        }
    }

    private void onCalibreLibrarySelected(@NonNull final CalibreLibrary library) {
        vb.calibreLibrary.setText(library.getName(), false);

        final BookshelfDao bookshelfDao = ServiceLocator.getInstance().getBookshelfDao();
        @SuppressWarnings("DataFlowIssue")
        final Bookshelf bookshelf = bookshelfDao
                .findBookshelf(getContext(), library.getMappedBookshelfId())
                .orElse(bookshelfDao.getDefault());
        vb.calibreMappedBookshelf.setText(getString(R.string.name_colon_value,
                                                    getString(R.string.lbl_bookshelf),
                                                    bookshelf.getName()));

        setSelectedLibrary(library);


        final Locale systemLocale = ServiceLocator.getInstance().getSystemLocaleList().get(0);
        final LocalDateTime date = new ISODateParser(systemLocale)
                .parse(library.getLastSyncDateAsString()).orElse(null);
        updateSyncDate(date);

        vb.archiveContent.setText(getString(R.string.name_colon_value,
                                            getString(R.string.lbl_books),
                                            String.valueOf(library.getTotalBooks())));
    }

    private void onSyncDateSet(@NonNull final String[] fieldKeys,
                               @NonNull final Long[] selections) {
        // The arrays have either one field (which can be null) or none
        if (selections.length > 0) {
            if (selections[0] == null) {
                updateSyncDate(null);
            } else {
                final LocalDateTime sd = Instant.ofEpochMilli(selections[0])
                                                .atZone(ZoneId.systemDefault())
                                                .toLocalDateTime();
                updateSyncDate(sd);
            }
        }
    }

    private void updateSyncDateVisibility() {
        final DataReader.Updates updateOption = vm.getUpdateOption();
        final boolean showSyncDateField =
                vm.getSyncServer().isSyncDateUserEditable()
                && (updateOption == DataReader.Updates.Skip
                    || updateOption == DataReader.Updates.OnlyNewer);
        vb.infSyncDate.setVisibility(showSyncDateField ? View.VISIBLE : View.GONE);
        vb.lblSyncDate.setVisibility(showSyncDateField ? View.VISIBLE : View.GONE);
    }

    /**
     * The value stored in the ViewModel is what we'll actually use.
     * The field is display-only.
     *
     * @param lastSyncDate to use
     */
    private void updateSyncDate(@Nullable final LocalDateTime lastSyncDate) {
        vm.setSyncDate(lastSyncDate);
        //noinspection DataFlowIssue
        vb.syncDate.setText(DateUtils.displayDate(getContext(), lastSyncDate));
    }

    @NonNull
    private CalibreLibrary getSelectedLibrary(final CalibreSyncReaderMetaData metaData) {
        // Get a previous selection (e.g. after screen rotation)
        @SuppressWarnings("deprecation")
        final CalibreLibrary library = vm.getExtraArgs()
                                         .getParcelable(CalibreSyncServer.BKEY_LIBRARY);
        // If nothing selected previously, fallback to the default from the server
        return library != null ? library : metaData.getLibrary();
    }

    private void setSelectedLibrary(@NonNull final CalibreLibrary library) {
        vm.getExtraArgs()
          .putParcelable(CalibreSyncServer.BKEY_LIBRARY, library);
    }

    private void readData() {
        if (vm.isReadyToGo()) {
            // prevent impatient users too start us twice
            getFab().setEnabled(false);

            if (progressDelegate == null) {
                progressDelegate = new ProgressDelegate(getProgressFrame())
                        .setTitle(R.string.action_sync_pull)
                        .setPreventSleep(true)
                        .setOnCancelListener(v -> vm.cancelTask(R.id.TASK_ID_IMPORT));
            }
            progressDelegate.show();
            vm.readData();
        } else {
            //noinspection DataFlowIssue
            Snackbar.make(getView(), R.string.warning_nothing_selected, Snackbar.LENGTH_SHORT)
                    .show();
            getFab().setEnabled(true);
        }
    }

    /**
     * Import finished: Step 1: Process the message.
     *
     * @param message to process
     */
    private void onReadDataFinished(@NonNull final LiveDataEvent<ResultCounters> message) {
        closeProgressDialog();

        message.process(resultCounters ->
                                onReadDataFinished(R.string.info_import_complete, resultCounters));
    }

    /**
     * Import finished/cancelled: Step 2: Inform the user.
     *
     * @param titleId for the dialog title; reports success or cancelled.
     * @param resultCounters  of the import
     */
    private void onReadDataFinished(@StringRes final int titleId,
                                    @NonNull final ResultCounters resultCounters) {
        final Context context = getContext();
        final String report;
        //noinspection DataFlowIssue
        final List<String> bulletPoints = resultCounters.createReport(context);
        if (bulletPoints.isEmpty()) {
            report = context.getString(R.string.info_nothing_to_do);
        } else {
            report = String.join("\n", bulletPoints);
        }

        // Always report back we have done a 'Read' (as opposed to a 'Write')
        final EnumSet<SyncContractOutput> result = EnumSet.of(SyncContractOutput.Read);
        if (resultCounters.booksDeleted > 0) {
            result.add(SyncContractOutput.Delete);
        }

        new MaterialAlertDialogBuilder(context)
                .setIcon(R.drawable.info_24px)
                .setTitle(titleId)
                .setMessage(report)
                .setPositiveButton(R.string.action_done, (d, w) -> {
                    //noinspection DataFlowIssue
                    SyncContractOutput.finishActivityAndSend(getActivity(), result);
                })
                .create()
                .show();
    }

    private void onReadDataCancelled(@NonNull final LiveDataEvent<ResultCounters> message) {
        closeProgressDialog();

        message.process(resultCounters -> {
            if (resultCounters != null) {
                onReadDataFinished(R.string.info_import_partially_complete, resultCounters);
            } else {
                showMessageAndFinishActivity(getString(R.string.cancelled));
            }
        });
    }

    private void onReadDataFailure(@NonNull final LiveDataEvent<Throwable> message) {
        closeProgressDialog();

        message.process(e -> {
            //noinspection DataFlowIssue
            ErrorDialog.show(getContext(), TAG, e,
                             vm.getSyncServer().getLabel(getContext()),
                             getString(R.string.error_import_failed),
                             (d, w) -> getActivity().finish());
        });
    }

    private void onProgress(@NonNull final LiveDataEvent<TaskProgress> message) {
        message.process(progress -> {
            if (progressDelegate == null) {
                progressDelegate = new ProgressDelegate(getProgressFrame())
                        .setTitle(R.string.action_sync_pull)
                        .setPreventSleep(true)
                        .setOnCancelListener(v -> vm.cancelTask(progress.taskId))
                        .show();
            }
            progressDelegate.onProgress(progress);
        });
    }

    private void closeProgressDialog() {
        if (progressDelegate != null) {
            progressDelegate.dismiss();
            progressDelegate = null;
        }
    }

    private final class ToolbarMenuProvider
            implements MenuProvider {

        @Override
        public void onCreateMenu(@NonNull final Menu menu,
                                 @NonNull final MenuInflater menuInflater) {

            menu.add(Menu.NONE, R.id.MENU_HELP, Menu.NONE, R.string.action_help)
                .setIcon(R.drawable.help_24px)
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS);
        }

        @Override
        public boolean onMenuItemSelected(@NonNull final MenuItem menuItem) {
            if (menuItem.getItemId() == R.id.MENU_HELP) {
                switch (vm.getSyncServer().getId()) {
                    case Calibre:
                        //noinspection DataFlowIssue
                        startActivity(GithubIntentFactory.calibre(getContext()));
                        break;
                    case StripInfo:
                        //noinspection DataFlowIssue
                        startActivity(GithubIntentFactory.help(getContext()));
                        break;
                }
            }
            return false;
        }
    }
}
