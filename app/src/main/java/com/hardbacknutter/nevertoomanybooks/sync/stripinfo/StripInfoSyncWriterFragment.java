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
package com.hardbacknutter.nevertoomanybooks.sync.stripinfo;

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

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.hardbacknutter.nevertoomanybooks.BaseFragment;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.activityresultcontracts.GithubIntentFactory;
import com.hardbacknutter.nevertoomanybooks.core.tasks.TaskProgress;
import com.hardbacknutter.nevertoomanybooks.databinding.FragmentSyncPushStripinfoBinding;
import com.hardbacknutter.nevertoomanybooks.dialogs.ErrorDialog;
import com.hardbacknutter.nevertoomanybooks.io.RecordType;
import com.hardbacknutter.nevertoomanybooks.io.ResultCounters;
import com.hardbacknutter.nevertoomanybooks.sync.SyncContractOutput;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerId;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerInput;
import com.hardbacknutter.nevertoomanybooks.sync.SyncWriterViewModel;
import com.hardbacknutter.nevertoomanybooks.tasks.ProgressDelegate;
import com.hardbacknutter.util.insets.InsetsListenerBuilder;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public class StripInfoSyncWriterFragment
        extends BaseFragment {

    /** Fragment/Log tag. */
    public static final String TAG = "StripInfoSyncWriterFragment";
    /** The ViewModel. */
    private SyncWriterViewModel vm;
    /** View Binding. */
    private FragmentSyncPushStripinfoBinding vb;
    @Nullable
    private ProgressDelegate progressDelegate;

    /**
     * Constructor.
     *
     * @return instance
     */
    @NonNull
    public static Fragment create() {
        final Fragment fragment = new StripInfoSyncWriterFragment();
        final SyncServerInput args = new SyncServerInput(SyncServerId.StripInfo);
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
        vb = FragmentSyncPushStripinfoBinding.inflate(inflater, container, false);
        return vb.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull final View view,
                              @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsListenerBuilder.fragmentRootView(view);

        final Toolbar toolbar = getToolbar();
        toolbar.setTitle(R.string.site_stripinfo_be);
        toolbar.addMenuProvider(new ToolbarMenuProvider(), getViewLifecycleOwner());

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
                             getString(R.string.site_stripinfo_be),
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
                startActivity(GithubIntentFactory.help(getContext()));
            }
            return false;
        }
    }
}
