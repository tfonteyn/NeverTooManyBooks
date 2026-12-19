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

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AutoCompleteTextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.MenuProvider;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;

import java.net.ConnectException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.hardbacknutter.nevertoomanybooks.BaseFragment;
import com.hardbacknutter.nevertoomanybooks.R;
import com.hardbacknutter.nevertoomanybooks.activityresultcontracts.GithubIntentFactory;
import com.hardbacknutter.nevertoomanybooks.core.widgets.adapters.ExtArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.databinding.FragmentCalibreLibraryMapperBinding;
import com.hardbacknutter.nevertoomanybooks.databinding.RowEditCalibreLibraryBinding;
import com.hardbacknutter.nevertoomanybooks.dialogs.ErrorDialog;
import com.hardbacknutter.nevertoomanybooks.entities.Bookshelf;
import com.hardbacknutter.nevertoomanybooks.entities.EntityArrayAdapter;
import com.hardbacknutter.nevertoomanybooks.sync.SyncReaderMetaData;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerId;
import com.hardbacknutter.nevertoomanybooks.sync.SyncServerInput;
import com.hardbacknutter.nevertoomanybooks.tasks.ProgressDelegate;
import com.hardbacknutter.util.insets.InsetsListenerBuilder;
import com.hardbacknutter.util.livedataevent.LiveDataEvent;

public class CalibreLibraryMappingFragment
        extends BaseFragment {

    /** Fragment/Log tag. */
    public static final String TAG = "CalibreLibraryMapFrag";

    private CalibreLibraryMappingViewModel vm;

    /** View Binding. */
    private FragmentCalibreLibraryMapperBinding vb;

    private List<Bookshelf> bookshelfList;
    private ExtArrayAdapter<CalibreLibrary> libraryAdapter;
    private ExtArrayAdapter<Bookshelf> bookshelfAdapter;

    @Nullable
    private ProgressDelegate progressDelegate;

    /**
     * Constructor.
     *
     * @return instance
     */
    @NonNull
    public static Fragment create() {
        final Fragment fragment = new CalibreLibraryMappingFragment();
        final SyncServerInput args = new SyncServerInput(SyncServerId.Calibre);
        fragment.setArguments(args.toBundle());
        return fragment;
    }

    @Override
    public void onCreate(@Nullable final Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        //noinspection DataFlowIssue
        vm = new ViewModelProvider(getActivity()).get(CalibreLibraryMappingViewModel.class);
        vm.init(requireContext(), SyncServerInput.fromBundle(requireArguments()));
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull final LayoutInflater inflater,
                             @Nullable final ViewGroup container,
                             @Nullable final Bundle savedInstanceState) {
        vb = FragmentCalibreLibraryMapperBinding.inflate(inflater, container, false);
        return vb.getRoot();
    }

    @SuppressWarnings("DataFlowIssue")
    @Override
    public void onViewCreated(@NonNull final View view,
                              @Nullable final Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        InsetsListenerBuilder.fragmentRootView(view);

        getToolbar().addMenuProvider(new ToolbarMenuProvider(), getViewLifecycleOwner());

        vm.onReadMetaDataFinished()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataFinished);
        vm.onReadMetaDataCancelled()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataCancelled);
        vm.onReadMetaDataFailure()
          .observe(getViewLifecycleOwner(), this::onReadMetaDataFailure);

        //noinspection DataFlowIssue
        libraryAdapter = new EntityArrayAdapter<>(getContext(), vm.getLibraries());
        vb.libraryName.setAdapter(libraryAdapter);
        vb.libraryName.setOnItemClickListener(
                (av, v, position, id) -> onLibrarySelected(position));

        bookshelfList = vm.getBookshelfList();
        bookshelfAdapter = new EntityArrayAdapter<>(getContext(), bookshelfList);
        vb.bookshelf.setAdapter(bookshelfAdapter);
        vb.bookshelf.setOnItemClickListener((av, v, position, id) -> {
            final Bookshelf bookshelf = bookshelfAdapter.getItem(position);
            //noinspection DataFlowIssue
            vm.mapBookshelfToLibrary(bookshelf);
            vb.bookshelf.setText(bookshelf.getName());
        });

        vb.btnCreate.setOnClickListener(btn -> {
            btn.setEnabled(false);
            @SuppressWarnings("DataFlowIssue")
            final Bookshelf bookshelf = vm.createLibraryAsBookshelf(getContext());
            addBookshelf(bookshelf, vb.bookshelf);
        });

        // We're only using the meta-data task, so just check if we already have libraries
        if (vm.getLibraries().isEmpty()) {
            readMetaData();
        } else {
            showOptions();
        }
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

        message.process(optMetaData -> optMetaData.ifPresent(metaData -> {
            Objects.requireNonNull(metaData);
            vm.processMetaData((CalibreSyncReaderMetaData) metaData);
            libraryAdapter.notifyDataSetChanged();

            showOptions();
        }));
    }

    private void onReadMetaDataCancelled(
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

            //noinspection DataFlowIssue
            ErrorDialog.show(getContext(), TAG, e,
                             getString(R.string.lbl_calibre_content_server), msg,
                             (d, w) -> {
                                 d.dismiss();
                                 // just pop, we're always called from a fragment
                                 getParentFragmentManager().popBackStack();
                             });
        });
    }

    /**
     * Update the screen with server specific options and values.
     */
    private void showOptions() {
        onLibrarySelected(0);
        vb.getRoot().setVisibility(View.VISIBLE);

        if (vm.getPluginInfo().isInstalled()) {
            vb.errCalibrePluginNotInstalled.setVisibility(View.GONE);
        } else {
            final String msg =
                    getString(R.string.a_space_b,
                              getString(R.string.warning_calibre_plugin_not_installed),
                              getString(R.string.info_select_help_for_more_info));
            vb.errCalibrePluginNotInstalled.setText(msg);
            vb.errCalibrePluginNotInstalled.setVisibility(View.VISIBLE);
        }
    }

    private void addBookshelf(@NonNull final Bookshelf bookshelf,
                              @NonNull final AutoCompleteTextView view) {
        bookshelfAdapter.add(bookshelf);
        view.setText(bookshelf.getName(), false);
        // ESSENTIAL STEP: force the internal filtered list to ALSO add the new object
        // See internal code for ArrayAdapter#add
        bookshelfAdapter.getFilter().filter(bookshelf.getName());
    }

    private void onLibrarySelected(final int position) {
        // remember and display data for the selected library
        vm.setCurrentLibrary(position);
        final CalibreLibrary library = vm.getCurrentLibrary();
        vb.libraryName.setText(library.getName(), false);

        bookshelfList.stream()
                     .filter(bookshelf -> bookshelf.getId() == library.getMappedBookshelfId())
                     .map(Bookshelf::getName)
                     .findFirst()
                     .ifPresent(vb.bookshelf::setText);

        vb.btnCreate.setEnabled(bookshelfList.stream()
                                             .map(Bookshelf::getName)
                                             .noneMatch(name -> name.equals(library.getName())));

        if (library.getVirtualLibraries().isEmpty()) {
            vb.headerVlibs.setVisibility(View.GONE);
            vb.virtualLibraries.setVisibility(View.GONE);
            vb.virtualLibraries.setAdapter(null);

        } else {
            vb.headerVlibs.setVisibility(View.VISIBLE);
            vb.virtualLibraries.setVisibility(View.VISIBLE);
            vb.virtualLibraries.setAdapter(new VirtualLibraryMapperAdapter());
        }
    }

    private void closeProgressDialog() {
        if (progressDelegate != null) {
            progressDelegate.dismiss();
            progressDelegate = null;
        }
    }

    public static class Holder
            extends RecyclerView.ViewHolder {

        @NonNull
        private final RowEditCalibreLibraryBinding vb;

        Holder(@NonNull final RowEditCalibreLibraryBinding vb) {
            super(vb.getRoot());
            this.vb = vb;
        }
    }

    public class VirtualLibraryMapperAdapter
            extends RecyclerView.Adapter<Holder> {

        /**
         * Constructor.
         */
        VirtualLibraryMapperAdapter() {
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull final ViewGroup parent,
                                         final int viewType) {
            final Context context = requireContext();

            final Holder holder = new Holder(RowEditCalibreLibraryBinding.inflate(
                    LayoutInflater.from(context), parent, false));

            holder.vb.bookshelf.setAdapter(bookshelfAdapter);
            holder.vb.bookshelf.setOnItemClickListener((av, v, position, id) -> {
                final Bookshelf bookshelf = bookshelfAdapter.getItem(position);
                //noinspection DataFlowIssue
                vm.mapBookshelfToVirtualLibrary(bookshelf, holder.getBindingAdapterPosition());
                holder.vb.bookshelf.setText(bookshelf.getName());
            });

            holder.vb.btnCreate.setOnClickListener(btn -> {
                btn.setEnabled(false);
                final Bookshelf bookshelf = vm.createVirtualLibraryAsBookshelf(
                        context, holder.getBindingAdapterPosition());
                addBookshelf(bookshelf, holder.vb.bookshelf);
            });

            return holder;
        }

        @Override
        public void onBindViewHolder(@NonNull final Holder holder,
                                     final int position) {
            final CalibreVirtualLibrary virtualLibrary = vm.getVirtualLibrary(position);
            holder.vb.libraryName.setText(virtualLibrary.getName());

            final String bookshelfName = bookshelfList
                    .stream()
                    .filter(bookshelf -> bookshelf.getId() == virtualLibrary.getMappedBookshelfId())
                    .map(Bookshelf::getName)
                    .findFirst()
                    .orElse("");
            holder.vb.bookshelf.setText(bookshelfName);

            final boolean enabled = bookshelfList
                    .stream()
                    .map(Bookshelf::getName)
                    .noneMatch(name -> name.equals(virtualLibrary.getName()));
            holder.vb.btnCreate.setEnabled(enabled);
        }

        @Override
        public int getItemCount() {
            return vm.getCurrentLibrary().getVirtualLibraries().size();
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
