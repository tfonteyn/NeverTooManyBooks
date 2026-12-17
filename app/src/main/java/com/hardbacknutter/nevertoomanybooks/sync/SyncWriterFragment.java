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

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.widget.Toolbar;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.snackbar.Snackbar;

import java.net.ConnectException;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import com.hardbacknutter.nevertoomanybooks.BaseFragment;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.nevertoomanybooks.core.widgets.adapters.ExtArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.databinding.FragmentSyncExportBinding;
import com.hardbacknutter.nevertoomanybooks.dialogs.ErrorDialog;
import com.hardbacknutter.nevertoomanybooks.dialogs.InfoPopup;
import com.hardbacknutter.nevertoomanybooks.entities.EntityArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreLibrary;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreSyncReaderMetaData;
import com.hardbacknutter.nevertoomanybooks.sync.calibre.CalibreSyncServer;
import com.hardbacknutter.nevertoomanybooks.tasks.ProgressDelegate;
import com.hardbacknutter.util.insets.InsetsListenerBuilder;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public class SyncWriterFragment
        extends BaseFragment {

    /** Fragment/Log tag. */
    public static final String TAG = "SyncWriterFragment";
    /** The ViewModel. */
    private SyncWriterViewModel vm;
    /** View Binding. */
    private FragmentSyncExportBinding vb;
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
        final Fragment fragment = new SyncWriterFragment();
        final SyncServerInput args = new SyncServerInput(syncServerId);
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
        vb = FragmentSyncExportBinding.inflate(inflater, container, false);
        return vb.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull final View view,
                              @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsListenerBuilder.fragmentRootView(view);

        final Toolbar toolbar = getToolbar();
        //noinspection DataFlowIssue
        toolbar.setTitle(vm.getDestinationDisplayName(getContext()));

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

        // This is for visualising only, books are always sync'd... there would be no point
        vb.cbxBooks.setChecked(true);
        vb.cbxBooks.setEnabled(false);

        // Covers are optional.
        vb.cbxCovers.setOnCheckedChangeListener((buttonView, isChecked) -> vm
                .setRecordType(isChecked, RecordType.Cover));

        vb.infExportNewAndUpdated.setOnClickListener(InfoPopup::show);

        vb.rbgBooks.setOnCheckedChangeListener((group, checkedId) -> vm
                .setIncremental(checkedId == vb.rbExportNewAndUpdated.getId()));

        vb.cbxDeleteRemovedBooks.setOnCheckedChangeListener((v, isChecked) -> vm
                .setDeleteLocalBooks(isChecked));

        final FloatingActionButton fab = getFab();
        fab.setImageResource(R.drawable.upload_24px);
        // GONE here; will be made visible in showOptions() together with the full UI.
        fab.setVisibility(View.GONE);
        fab.setOnClickListener(v -> writeData());

        // If the user rotated the screen while the task was already started,
        // we won't show the options... this simplifies things a little.
        if (!vm.isRunning()) {
            // The task is NOT yet running.
            showOptions();
        }
    }

    /**
     * Show the options screen to the user.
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
        vb.cbxCovers.setChecked(recordTypes.contains(RecordType.Cover));

        final boolean incremental = vm.isIncremental();
        vb.rbExportAll.setChecked(!incremental);
        vb.rbExportNewAndUpdated.setChecked(incremental);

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

    private void onReadMetaDataFinished(@NonNull final
                                        LiveDataEvent<Optional<SyncReaderMetaData>> message) {
        closeProgressDialog();

        message.process(optMetaData -> optMetaData.ifPresent(this::showMetaData));
    }

    @SuppressWarnings("WeakerAccess")
    protected void onReadMetaDataCancelled(@NonNull final
                                           LiveDataEvent<Optional<SyncReaderMetaData>> message) {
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
            //noinspection DataFlowIssue
            ErrorDialog.show(getContext(), TAG, e, msg, (d, w) -> getActivity().finish());
        });
    }

    /**
     * Display the name of the server + any valid data we can get from it.
     *
     * @param metaData as read from the import source (sync server)
     */
    private void showMetaData(@Nullable final SyncReaderMetaData metaData) {
        if (metaData == null) {
            vb.lblCalibreLibrary.setVisibility(View.GONE);
        } else {
            switch (vm.getSyncServer().getId()) {
                case Calibre: {
                    vb.lblCalibreLibrary.setVisibility(View.VISIBLE);
                    showCalibreMetaData((CalibreSyncReaderMetaData) metaData);
                    break;
                }
                case StripInfo:
                default: {
                    vb.lblCalibreLibrary.setVisibility(View.GONE);
                    break;
                }
            }
        }
    }

    private void showCalibreMetaData(@NonNull final CalibreSyncReaderMetaData metaData) {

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
            @SuppressWarnings("deprecation")
            CalibreLibrary library = vm.getExtraArgs()
                                       .getParcelable(CalibreSyncServer.BKEY_LIBRARY);
            // Fallback to the default from the server
            if (library == null) {
                library = metaData.getLibrary();
            }
            onCalibreLibrarySelected(library);
        }
    }

    private void onCalibreLibrarySelected(@NonNull final CalibreLibrary library) {
        vb.calibreLibrary.setText(library.getName(), false);

        vm.getExtraArgs()
          .putParcelable(CalibreSyncServer.BKEY_LIBRARY, library);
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

        message.process(writerResults -> {
            final List<String> items = extractExportedItems(writerResults);
            if (items.isEmpty()) {
                //noinspection DataFlowIssue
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
                final String itemList = items
                        .stream()
                        .map(s -> getString(R.string.list_element, s))
                        .collect(Collectors.joining("\n"));

                //noinspection DataFlowIssue
                new MaterialAlertDialogBuilder(getContext())
                        .setIcon(R.drawable.info_24px)
                        .setTitle(R.string.info_export_successful)
                        .setMessage(itemList)
                        .setPositiveButton(R.string.action_done, (d, w) -> {
                            //noinspection DataFlowIssue
                            SyncContractOutput.Write.finishActivityAndSend(getActivity());
                        })
                        .create()
                        .show();
            }
        });
    }

    @NonNull
    private List<String> extractExportedItems(@NonNull final ResultCounters result) {
        final List<String> items = new ArrayList<>();

        if (result.booksUpdated > 0) {
            items.add(getString(R.string.name_colon_value,
                                getString(R.string.lbl_books),
                                String.valueOf(result.booksUpdated)));
        }
        if (result.imagesUpdated > 0) {
            items.add(getString(R.string.name_colon_value,
                                getString(R.string.lbl_covers),
                                String.valueOf(result.imagesUpdated)));
        }
        return items;
    }

    private void onWriteDataCancelled(@NonNull final LiveDataEvent<ResultCounters> message) {
        closeProgressDialog();

        message.process(ignored -> showMessageAndFinishActivity(getString(R.string.cancelled)));
    }

    private void onWriteDataFailure(@NonNull final LiveDataEvent<Throwable> message) {
        closeProgressDialog();
        // TODO: give user detailed information why the export failed
        message.process(e -> {
            //noinspection DataFlowIssue
            ErrorDialog.show(getContext(), TAG, e, getString(R.string.error_export_failed),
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
}
