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
package com.hardbacknutter.nevertoomanybooks.sync.calibre;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.net.ConnectException;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.BaseFragment;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.ServiceLocator;
import com.hardbacknutter.nevertoomanybooks.activityresultcontracts.GithubIntentFactory;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.nevertoomanybooks.core.widgets.adapters.ExtArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.database.dao.BookshelfDao;
import com.hardbacknutter.nevertoomanybooks.databinding.FragmentSyncPushCalibreBinding;
import com.hardbacknutter.nevertoomanybooks.dialogs.ErrorDialog;
import com.hardbacknutter.nevertoomanybooks.entities.Bookshelf;
import com.hardbacknutter.nevertoomanybooks.entities.EntityArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.SyncContractOutput;
import com.hardbacknutter.nevertoomanybooks.sync.SyncReaderMetaData;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerId;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerInput;
import com.hardbacknutter.nevertoomanybooks.sync.SyncWriterViewModel;
import com.hardbacknutter.nevertoomanybooks.tasks.ProgressDelegate;
import com.hardbacknutter.util.insets.InsetsListenerBuilder;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public class CalibreSyncWriterFragment
        extends BaseFragment {

    /** Fragment/Log tag. */
    public static final String TAG = "StripInfoSyncWriterFragment";
    /** The ViewModel. */
    private SyncWriterViewModel vm;
    /** View Binding. */
    private FragmentSyncPushCalibreBinding vb;
    @Nullable
    private ProgressDelegate progressDelegate;

    /**
     * Constructor.
     *
     * @return instance
     */
    @NonNull
    public static Fragment create() {
        final Fragment fragment = new CalibreSyncWriterFragment();
        final SyncServerInput args = new SyncServerInput(SyncServerId.Calibre);
        fragment.setArguments(args.toBundle());
        return fragment;
    }

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        //noinspection DataFlowIssue
        vm = new ViewModelProvider(getActivity()).get(SyncWriterViewModel.class);
        //noinspection DataFlowIssue
        vm.init(getContext(), SyncServerInput.fromBundle(requireArguments()));
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        vb = FragmentSyncPushCalibreBinding.inflate(inflater, container, false);
        return vb.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull final View view,
                              @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsListenerBuilder.fragmentRootView(view);

        final Toolbar toolbar = getToolbar();
        toolbar.setTitle(R.string.lbl_calibre_content_server);
        toolbar.addMenuProvider(new ToolbarMenuProvider(), getViewLifecycleOwner());

        vm.onReadMetaDataFinished()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataFinished);
        vm.onReadMetaDataCancelled()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataCancelled);
        vm.onReadMetaDataFailure()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataFailure);

        vm.onWriteDataFinished().observe(getViewLifecycleOwner(), this::onWriteDataFinished);
        vm.onWriteDataCancelled().observe(getViewLifecycleOwner(), this::onWriteDataCancelled);
        vm.onWriteDataFailure().observe(getViewLifecycleOwner(), this::onWriteDataFailure);

        vm.onProgress().observe(getViewLifecycleOwner(), this::onProgress);


        vb.rbgBooks.setOnCheckedChangeListener(
                (group, checkedId) -> setWhichBooks(checkedId));

        vb.cbxIncremental.setOnCheckedChangeListener(
                (v, isChecked) -> vm.setIncremental(isChecked));

        vb.cbxCovers.setOnCheckedChangeListener((v, isChecked) -> vm
                .setRecordType(isChecked, RecordType.Cover));

        vb.cbxDeleteRemovedBooks.setOnCheckedChangeListener((v, isChecked) -> vm
                .setDeleteLocalBooks(isChecked));

        final FloatingActionButton fab = getFab();
        fab.setImageResource(R.drawable.upload_24px);
        fab.setVisibility(View.GONE);
        fab.setOnClickListener(v -> writeData());

        updateOptions();

        // is either the metadata or the write task already running ? (i.e. after a device rotation)
        if (!vm.isRunning()) {
            final Optional<SyncReaderMetaData> metaData = vm.getMetaData();
            if (metaData.isPresent()) {
                showMetaData((CalibreSyncReaderMetaData) metaData.get());
            } else {
                readMetaData();
            }
        }
    }

    private void updateOptions() {
        @Nullable
        final PluginInfo plugin = vm.getMetaData()
                                    .map(CalibreSyncReaderMetaData.class::cast)
                                    .map(CalibreSyncReaderMetaData::getPluginInfo)
                                    .orElse(null);
        updatePluginMessage(plugin);
        updateNewBooksOption(plugin);

        switch (getWhichBooks()) {
            case PreviouslySyncedAllBookshelves:
                vb.rbgBooks.check(vb.rbPushPreviouslySyncedAllBookshelves.getId());
                break;
            case PreviouslySyncedMappedBookshelfOnly:
                vb.rbgBooks.check(vb.rbPushMappedBookshelfOnly.getId());
                break;
            case MappedBookshelfIncludingNewBooks:
                vb.rbgBooks.check(vb.rbPushMappedBookshelfIncludingNewBooks.getId());
                break;
        }

        vb.cbxIncremental.setChecked(vm.isIncremental());

        vb.cbxCovers.setChecked(vm.getRecordTypes().contains(RecordType.Cover));

        vb.cbxDeleteRemovedBooks.setChecked(vm.isDeleteLocalBooks());
    }

    private void updatePluginMessage(@Nullable final PluginInfo plugin) {
        if (plugin == null || plugin.isInstalled()) {
            // No metadata (yet) or it's installed. Hide the warning.
            vb.errCalibrePluginNotInstalled.setVisibility(View.GONE);
            return;
        }

        // Show the warning at the top of the screen
        final String msg =
                getString(R.string.a_space_b,
                          getString(R.string.warning_calibre_plugin_not_installed),
                          getString(R.string.info_select_help_for_more_info));
        vb.errCalibrePluginNotInstalled.setText(msg);
        vb.errCalibrePluginNotInstalled.setVisibility(View.VISIBLE);
    }

    private void updateNewBooksOption(@Nullable final PluginInfo plugin) {
        if (plugin == null) {
            // No metadata (yet), disable and hide warning
            vb.rbPushMappedBookshelfIncludingNewBooks.setEnabled(false);
            vb.calibreMappedBookshelfAddNewBooksWarning.setVisibility(View.GONE);
            return;
        }

        if (plugin.isInstalled(1, 1, 0)) {
            // it's installed, enable and hide warning
            vb.rbPushMappedBookshelfIncludingNewBooks.setEnabled(true);
            vb.calibreMappedBookshelfAddNewBooksWarning.setVisibility(View.GONE);
            return;
        }


        String msg = getString(R.string.warning_calibre_plugin_update_required);
        if (plugin.isInstalled()) {
            // Top banner is NOT shown, add the 'see help' text
            msg = msg + '\n' + getString(R.string.info_select_help_for_more_info);
        }

        vb.rbPushMappedBookshelfIncludingNewBooks.setEnabled(false);
        vb.calibreMappedBookshelfAddNewBooksWarning.setVisibility(View.VISIBLE);
        vb.calibreMappedBookshelfAddNewBooksWarning.setText(msg);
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

        message.process(optMetaData -> optMetaData
                .map(metaData -> (CalibreSyncReaderMetaData) metaData)
                .ifPresent(this::showMetaData));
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
                             getString(R.string.lbl_calibre_content_server),
                             msg,
                             (d, w) -> getActivity().finish());
        });
    }


    /**
     * Display the name of the server + any valid data we can get from it.
     *
     * @param metaData as read from the import source (sync server)
     */
    private void showMetaData(@NonNull final CalibreSyncReaderMetaData metaData) {

        final List<CalibreLibrary> libraries = metaData.getAllLibraries();

        final CalibreLibrary selectedLibrary;
        if (libraries.size() == 1) {
            // shortcut...
            selectedLibrary = libraries.get(0);
        } else {
            //noinspection DataFlowIssue
            final ExtArrayAdapter<CalibreLibrary> adapter =
                    new EntityArrayAdapter<>(getContext(), libraries);

            vb.calibreLibrary.setAdapter(adapter);
            vb.calibreLibrary.setOnItemClickListener(
                    (av, v, position, id) -> setSelectedLibrary(libraries.get(position)));

            selectedLibrary = getSelectedLibrary(metaData);
        }

        setSelectedLibrary(selectedLibrary);
        updateOptions();

        // ready for the user to start the push
        getFab().setVisibility(View.VISIBLE);
    }

    private void setSelectedLibrary(@NonNull final CalibreLibrary library) {
        vb.calibreLibrary.setText(library.getName(), false);

        final BookshelfDao bookshelfDao = ServiceLocator.getInstance().getBookshelfDao();
        @SuppressWarnings("DataFlowIssue")
        final Bookshelf bookshelf = bookshelfDao
                .findBookshelf(getContext(), library.getMappedBookshelfId())
                .orElse(bookshelfDao.getDefault());
        vb.calibreMappedBookshelf.setText(getString(R.string.name_colon_value,
                                                    getString(R.string.lbl_bookshelf),
                                                    bookshelf.getName()));

        vm.getExtraArgs()
          .putParcelable(CalibreSyncServer.BKEY_LIBRARY, library);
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

    @NonNull
    private WhichBooks getWhichBooks() {
        @SuppressWarnings("deprecation")
        final WhichBooks whichBooks =
                vm.getExtraArgs().getParcelable(CalibreSyncServer.BKEY_WHICH_BOOKS);

        if (whichBooks == WhichBooks.MappedBookshelfIncludingNewBooks
            && !vb.rbPushMappedBookshelfIncludingNewBooks.isEnabled()) {
            return WhichBooks.DEFAULT;
        }

        return whichBooks != null ? whichBooks : WhichBooks.DEFAULT;
    }

    private void setWhichBooks(final int checkedId) {
        final WhichBooks which;

        if (checkedId == vb.rbPushMappedBookshelfOnly.getId()) {
            which = WhichBooks.PreviouslySyncedMappedBookshelfOnly;
        } else if (checkedId == vb.rbPushMappedBookshelfIncludingNewBooks.getId()) {
            which = WhichBooks.MappedBookshelfIncludingNewBooks;
        } else {
            which = WhichBooks.DEFAULT;
        }

        vm.getExtraArgs().putParcelable(CalibreSyncServer.BKEY_WHICH_BOOKS, which);
    }


    private void writeData() {
        if (vm.isReadyToGo()) {
            // prevent impatient users too start us twice
            getFab().setEnabled(false);

            if (progressDelegate == null) {
                progressDelegate = new ProgressDelegate(getProgressFrame())
                        .setTitle(R.string.action_sync_push)
                        .setPreventSleep(true)
                        .setOnCancelListener(v -> vm.cancelTask(R.id.TASK_ID_EXPORT));
            }
            progressDelegate.show();
            vm.writeData();
        } else {
            //noinspection DataFlowIssue
            Snackbar.make(getView(), R.string.warning_nothing_selected, Snackbar.LENGTH_SHORT)
                    .show();
            getFab().setEnabled(true);
        }
    }

    /**
     * Export finished/failed: Process the result.
     *
     * @param message to process
     */
    private void onWriteDataFinished(@NonNull final LiveDataEvent<ResultCounters> message) {
        closeProgressDialog();

        message.process(resultCounters -> {

            //noinspection DataFlowIssue
            final List<String> items = resultCounters.createReport(getContext());
            if (items.isEmpty()) {
                new MaterialAlertDialogBuilder(getContext())
                        .setIcon(R.drawable.info_24px)
                        .setTitle(R.string.title_backup_and_export)
                        .setMessage(R.string.info_nothing_to_do)
                        .setPositiveButton(R.string.action_done, (d, w) -> {
                            // no result, just quit
                            //noinspection DataFlowIssue
                            getActivity().setResult(Activity.RESULT_OK);
                            getActivity().finish();
                        })
                        .create()
                        .show();
            } else {
                final String itemList = String.join("\n", items);

                // Always report back we have done a 'Write' (as opposed to a 'Read')
                final EnumSet<SyncContractOutput> result = EnumSet.of(SyncContractOutput.Write);
                if (resultCounters.booksDeleted > 0) {
                    result.add(SyncContractOutput.Delete);
                }

                new MaterialAlertDialogBuilder(getContext())
                        .setIcon(R.drawable.info_24px)
                        .setTitle(R.string.info_export_successful)
                        .setMessage(itemList)
                        .setPositiveButton(R.string.action_done, (d, w) -> {
                            //noinspection DataFlowIssue
                            SyncContractOutput.finishActivityAndSend(getActivity(), result);
                        })
                        .create()
                        .show();
            }
        });
    }

    private void onWriteDataCancelled(@NonNull final LiveDataEvent<ResultCounters> message) {
        closeProgressDialog();

        message.process(ignored -> showMessageAndFinishActivity(getString(R.string.cancelled)));
    }

    private void onWriteDataFailure(@NonNull final LiveDataEvent<Throwable> message) {
        closeProgressDialog();
        // TODO: give user detailed information why the export failed
        message.process(e -> {
            final Context context = getContext();
            //noinspection DataFlowIssue
            ErrorDialog.show(context, TAG, e,
                             getString(R.string.lbl_calibre_content_server),
                             getString(R.string.error_export_failed),
                             (d, w) -> getActivity().finish());
        });
    }

    private void onProgress(@NonNull final LiveDataEvent<TaskProgress> message) {
        message.process(progress -> {
            if (progressDelegate == null) {
                progressDelegate = new ProgressDelegate(getProgressFrame())
                        .setTitle(R.string.action_sync_push)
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
                //noinspection DataFlowIssue
                startActivity(GithubIntentFactory.calibre(getContext()));
            }
            return false;
        }
    }
}
