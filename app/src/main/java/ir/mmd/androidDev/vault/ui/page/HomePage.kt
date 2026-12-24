@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package ir.mmd.androidDev.vault.ui.page

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HeartBroken
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SelectableDropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ir.mmd.androidDev.vault.R
import ir.mmd.androidDev.vault.VaultViewModel
import ir.mmd.androidDev.vault.VaultViewModel.LoadState
import ir.mmd.androidDev.vault.data.Category
import ir.mmd.androidDev.vault.data.VaultItem
import ir.mmd.androidDev.vault.model.AppSettings
import ir.mmd.androidDev.vault.model.AppSettings.SortOrder
import ir.mmd.androidDev.vault.ui.component.CategoryBadge
import ir.mmd.androidDev.vault.ui.component.ConfirmDialog
import ir.mmd.androidDev.vault.ui.component.MorphingShape
import ir.mmd.androidDev.vault.ui.component.PageMaxWidth
import ir.mmd.androidDev.vault.ui.component.PageTitle
import ir.mmd.androidDev.vault.ui.component.TonalIconButton
import ir.mmd.androidDev.vault.ui.component.flyingBetweenPages
import ir.mmd.androidDev.vault.ui.component.icon
import ir.mmd.androidDev.vault.ui.component.label
import ir.mmd.androidDev.vault.ui.component.softTextFieldColors
import ir.mmd.androidDev.vault.util.SecretClipboard
import ir.mmd.androidDev.vault.util.relativeTime
import kotlinx.coroutines.delay
import java.text.Collator

/** What the row of buttons above the list narrows it down to: everything, the favorites or one category. */
private const val ALL = "all"
private const val FAVORITES = "favorites"

@Composable
fun HomePage(
	viewModel: VaultViewModel,
	onOpen: (id: String) -> Unit,
	onAdd: (Category) -> Unit,
	onEdit: (VaultItem) -> Unit,
	onOpenSettings: () -> Unit
) {
	val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
	val items = viewModel.items
	val query = viewModel.search.text
	var filter by rememberSaveable { mutableStateOf(ALL) }
	var addMenuOpen by rememberSaveable { mutableStateOf(false) }
	var deleting by remember { mutableStateOf<VaultItem?>(null) }
	val motion = MaterialTheme.motionScheme
	
	val filters = remember(items) {
		buildList {
			add(ALL)
			if (items.any { it.favorite }) add(FAVORITES)
			Category.entries.filterTo(mutableListOf()) { category -> items.any { it.category == category } }.mapTo(this) { it.name }
		}
	}
	// The last item of the category may just have been deleted.
	val activeFilter = if (filter in filters) filter else ALL
	val shown = remember(items, query.toString(), activeFilter, AppSettings.sortOrder) {
		items.search(query).filter {
			when (activeFilter) {
				ALL -> true
				FAVORITES -> it.favorite
				else -> it.category.name == activeFilter
			}
		}.sorted(AppSettings.sortOrder)
	}
	
	BackHandler(query.isNotEmpty() || activeFilter != ALL) {
		viewModel.search.clearText()
		filter = ALL
	}
	
	Box(Modifier.fillMaxSize()) {
		Scaffold(
			containerColor = MaterialTheme.colorScheme.surfaceContainer,
			contentWindowInsets = WindowInsets.safeDrawing,
			modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
			topBar = {
				LargeFlexibleTopAppBar(
					title = { PageTitle(stringResource(R.string.app_name)) },
					subtitle = {
						if (items.isNotEmpty()) {
							Text(pluralStringResource(R.plurals.item_count, items.size, items.size))
						}
					},
					actions = {
						if (items.isNotEmpty()) SortButton()
						TonalIconButton(Icons.Rounded.Settings, stringResource(R.string.text_settings), Modifier.padding(horizontal = 8.dp), onOpenSettings)
					},
					colors = TopAppBarDefaults.topAppBarColors(
						containerColor = MaterialTheme.colorScheme.surfaceContainer,
						scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
					),
					scrollBehavior = scrollBehavior
				)
			}
		) { padding ->
			AnimatedContent(
				targetState = if (viewModel.loadState == LoadState.Ready) items.isEmpty() else null,
				label = "content",
				contentAlignment = Alignment.TopCenter,
				transitionSpec = {
					fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), 0.92f) togetherWith fadeOut(motion.fastEffectsSpec())
				},
				modifier = Modifier.fillMaxSize()
			) { empty ->
				when (empty) {
					null -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
						if (viewModel.loadState == LoadState.Failed) LoadFailure(viewModel) else ContainedLoadingIndicator(Modifier.size(96.dp))
					}
					
					true -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
						Placeholder(
							icon = Icons.Rounded.Add,
							title = stringResource(R.string.empty_title),
							text = stringResource(R.string.empty_text)
						)
					}
					
					false -> Column(
						horizontalAlignment = Alignment.CenterHorizontally,
						modifier = Modifier.padding(top = padding.calculateTopPadding() + 8.dp)
					) {
						SearchField(viewModel.search)
						FilterRow(filters, activeFilter) { filter = it }
						ItemList(
							items = shown,
							onOpen = onOpen,
							onEdit = onEdit,
							onToggleFavorite = { viewModel.toggleFavorite(it.id) },
							onDelete = { deleting = it }
						)
					}
				}
			}
		}
		
		if (viewModel.loadState == LoadState.Ready) {
			AddMenu(addMenuOpen, { addMenuOpen = it }) {
				addMenuOpen = false
				onAdd(it)
			}
		}
	}
	
	deleting?.let { item ->
		DeleteDialog(item, onDelete = { viewModel.delete(item.id) }, onDismissRequest = { deleting = null })
	}
}

@Composable
fun DeleteDialog(item: VaultItem, onDelete: () -> Unit, onDismissRequest: () -> Unit) = ConfirmDialog(
	icon = Icons.Rounded.Delete,
	title = stringResource(R.string.delete_title),
	text = stringResource(R.string.delete_text, item.title),
	confirmLabel = stringResource(R.string.text_delete),
	onConfirm = {
		onDismissRequest()
		onDelete()
	},
	onDismissRequest = onDismissRequest
)

private fun List<VaultItem>.search(query: CharSequence): List<VaultItem> {
	val terms = query.split(' ').filter { it.isNotBlank() }
	return filter { item -> terms.all { item.title.contains(it, ignoreCase = true) } }
}

private fun List<VaultItem>.sorted(order: SortOrder): List<VaultItem> {
	val collator = Collator.getInstance()
	return when (order) {
		SortOrder.Name -> sortedWith { a, b -> collator.compare(a.title, b.title) }
		SortOrder.Newest -> sortedByDescending { it.updatedAt }
	}
}

@Composable
private fun SortButton() {
	var open by remember { mutableStateOf(false) }
	Box {
		TonalIconButton(Icons.AutoMirrored.Rounded.Sort, stringResource(R.string.text_sort)) { open = true }
		DropdownMenuPopup(open, { open = false }) {
			DropdownMenuGroup(MenuDefaults.groupShapes()) {
				SortOrder.entries.forEachIndexed { index, order ->
					SelectableDropdownMenuItem(
						selected = AppSettings.sortOrder == order,
						onClick = {
							AppSettings.sortOrder = order
							open = false
						},
						text = {
							Text(stringResource(if (order == SortOrder.Name) R.string.sort_name else R.string.sort_newest))
						},
						shapes = MenuDefaults.itemShape(index, SortOrder.entries.size),
						selectedLeadingIcon = { Icon(Icons.Rounded.Check, null) }
					)
				}
			}
		}
	}
}

@Composable
private fun SearchField(state: TextFieldState) = TextField(
	state = state,
	placeholder = { Text(stringResource(R.string.search_field_placeholder)) },
	leadingIcon = { Icon(Icons.Rounded.Search, null) },
	trailingIcon = {
		AnimatedVisibility(
			state.text.isNotEmpty(),
			enter = fadeIn() + scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()),
			exit = fadeOut() + scaleOut()
		) {
			IconButton({ state.clearText() }) { Icon(Icons.Rounded.Close, stringResource(R.string.text_clear)) }
		}
	},
	lineLimits = TextFieldLineLimits.SingleLine,
	shape = CircleShape,
	colors = softTextFieldColors(),
	modifier = Modifier
		.widthIn(max = PageMaxWidth)
		.fillMaxWidth()
		.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
		.padding(horizontal = 16.dp)
)

@Composable
private fun FilterRow(filters: List<String>, active: String, onSelect: (String) -> Unit) = LazyRow(
	horizontalArrangement = Arrangement.spacedBy(8.dp),
	contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
	modifier = Modifier
		.widthIn(max = PageMaxWidth)
		.fillMaxWidth()
		.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
) {
	items(filters, key = { it }) { filter ->
		val category = Category.entries.find { it.name == filter }
		ToggleButton(
			checked = filter == active,
			onCheckedChange = { onSelect(if (it) filter else ALL) },
			icon = when {
				category != null -> category.icon
				filter == FAVORITES -> Icons.Rounded.Star
				else -> null
			}?.let { { Icon(it, null, Modifier.size(ToggleButtonDefaults.IconSize)) } },
			colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceBright),
			modifier = Modifier.animateItem()
		) {
			Text(
				stringResource(
					when {
						category != null -> category.label
						filter == FAVORITES -> R.string.filter_favorites
						else -> R.string.filter_all
					}
				)
			)
		}
	}
}

@Composable
private fun ItemList(
	items: List<VaultItem>,
	onOpen: (id: String) -> Unit,
	onEdit: (VaultItem) -> Unit,
	onToggleFavorite: (VaultItem) -> Unit,
	onDelete: (VaultItem) -> Unit
) {
	val motion = MaterialTheme.motionScheme
	// Items only cascade in when the vault opens, not every time the user comes back to the list.
	var cascaded by rememberSaveable { mutableStateOf(false) }
	LaunchedEffect(Unit) {
		delay(700)
		cascaded = true
	}
	
	Box(contentAlignment = Alignment.TopCenter) {
		LazyColumn(
			verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
			contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 128.dp),
			modifier = Modifier
				.widthIn(max = PageMaxWidth)
				.fillMaxSize()
				.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
		) {
			itemsIndexed(items, key = { _, item -> item.id }) { index, item ->
				val entrance = remember { Animatable(if (cascaded) 1f else 0f) }
				LaunchedEffect(Unit) {
					if (entrance.value == 1f) return@LaunchedEffect
					delay(index * 35L)
					entrance.animateTo(1f, motion.slowSpatialSpec())
				}
				
				ItemRow(
					item = item,
					index = index,
					count = items.size,
					onOpen = { onOpen(item.id) },
					onEdit = { onEdit(item) },
					onToggleFavorite = { onToggleFavorite(item) },
					onDelete = { onDelete(item) },
					modifier = Modifier
						.animateItem(motion.defaultEffectsSpec(), motion.defaultSpatialSpec(), motion.fastEffectsSpec())
						.graphicsLayer {
							alpha = entrance.value.coerceIn(0f, 1f)
							translationY = (1 - entrance.value) * 48.dp.toPx()
						}
				)
			}
		}
		
		AnimatedVisibility(
			items.isEmpty(),
			enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec(), 0.8f),
			exit = fadeOut(motion.fastEffectsSpec())
		) {
			Placeholder(Icons.Rounded.SearchOff, stringResource(R.string.no_results_title), stringResource(R.string.no_results_text))
		}
	}
}

@Composable
private fun ItemRow(
	item: VaultItem,
	index: Int,
	count: Int,
	onOpen: () -> Unit,
	onEdit: () -> Unit,
	onToggleFavorite: () -> Unit,
	onDelete: () -> Unit,
	modifier: Modifier
) {
	val context = LocalContext.current
	val haptics = LocalHapticFeedback.current
	var menuOpen by remember { mutableStateOf(false) }
	
	fun copy() {
		SecretClipboard.copy(context, item.contentToCopy())
		haptics.performHapticFeedback(HapticFeedbackType.Confirm)
	}
	
	Box(modifier) {
		SegmentedListItem(
			onClick = onOpen,
			shapes = ListItemDefaults.segmentedShapes(index, count),
			onLongClick = {
				haptics.performHapticFeedback(HapticFeedbackType.LongPress)
				menuOpen = true
			},
			onLongClickLabel = stringResource(R.string.text_more),
			verticalAlignment = Alignment.CenterVertically,
			colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
			contentPadding = PaddingValues(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 12.dp),
			leadingContent = { CategoryBadge(item.category, 48.dp, Modifier.flyingBetweenPages("badge-${item.id}")) },
			supportingContent = {
				val category = stringResource(item.category.label)
				Text(
					if (item.updatedAt == 0L) category else stringResource(R.string.item_subtitle, category, relativeTime(item.updatedAt)),
					maxLines = 1,
					overflow = TextOverflow.Ellipsis
				)
			},
			trailingContent = {
				Row(verticalAlignment = Alignment.CenterVertically) {
					AnimatedVisibility(item.favorite, enter = scaleIn(MaterialTheme.motionScheme.fastSpatialSpec()), exit = scaleOut()) {
						Icon(
							Icons.Rounded.Star,
							stringResource(R.string.text_favorite),
							Modifier.size(20.dp),
							tint = MaterialTheme.colorScheme.tertiary
						)
					}
					IconButton(::copy, IconButtonDefaults.shapes()) {
						Icon(Icons.Rounded.ContentCopy, stringResource(R.string.copy_item, item.title))
					}
				}
			}
		) {
			Text(
				item.title,
				style = MaterialTheme.typography.titleMediumEmphasized,
				maxLines = 1,
				overflow = TextOverflow.Ellipsis,
				modifier = Modifier.flyingBetweenPages("title-${item.id}")
			)
		}
		
		DropdownMenuPopup(menuOpen, { menuOpen = false }) {
			@Composable
			fun Option(index: Int, count: Int, icon: ImageVector, text: Int, action: () -> Unit) = DropdownMenuItem(
				onClick = {
					menuOpen = false
					action()
				},
				text = { Text(stringResource(text)) },
				shape = MenuDefaults.itemShape(index, count).shape,
				leadingIcon = { Icon(icon, null) }
			)
			
			DropdownMenuGroup(MenuDefaults.groupShape(0, 2)) {
				Option(0, 3, Icons.Rounded.ContentCopy, R.string.text_copy, ::copy)
				Option(
					1, 3,
					if (item.favorite) Icons.Rounded.StarOutline else Icons.Rounded.Star,
					if (item.favorite) R.string.text_unfavorite else R.string.text_add_favorite,
					onToggleFavorite
				)
				Option(2, 3, Icons.Rounded.Edit, R.string.text_edit, onEdit)
			}
			Spacer(Modifier.height(MenuDefaults.GroupSpacing))
			DropdownMenuGroup(MenuDefaults.groupShape(1, 2)) {
				Option(0, 1, Icons.Rounded.Delete, R.string.text_delete, onDelete)
			}
		}
	}
}

@Composable
private fun BoxScope.AddMenu(expanded: Boolean, onExpandedChange: (Boolean) -> Unit, onAdd: (Category) -> Unit) {
	BackHandler(expanded) { onExpandedChange(false) }
	
	FloatingActionButtonMenu(
		expanded = expanded,
		button = {
			val description = stringResource(if (expanded) R.string.text_expanded else R.string.text_collapsed)
			ToggleFloatingActionButton(
				checked = expanded,
				onCheckedChange = onExpandedChange,
				modifier = Modifier.semantics { stateDescription = description }
			) {
				val painter = rememberVectorPainter(if (checkedProgress > 0.5f) Icons.Rounded.Close else Icons.Rounded.Add)
				Icon(painter, stringResource(R.string.text_add), Modifier.animateIcon({ checkedProgress }))
			}
		},
		modifier = Modifier.align(Alignment.BottomEnd).windowInsetsPadding(WindowInsets.navigationBars)
	) {
		Category.entries.forEach { category ->
			FloatingActionButtonMenuItem(
				onClick = { onAdd(category) },
				text = { Text(stringResource(category.label)) },
				icon = { Icon(category.icon, null) }
			)
		}
	}
}

@Composable
private fun Placeholder(icon: ImageVector, title: String, text: String) = Column(
	horizontalAlignment = Alignment.CenterHorizontally,
	modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 40.dp, vertical = 24.dp)
) {
	MorphingShape(168.dp, MaterialTheme.colorScheme.secondaryContainer) {
		Icon(icon, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.onSecondaryContainer)
	}
	Spacer(Modifier.height(32.dp))
	Text(
		title,
		style = MaterialTheme.typography.headlineMediumEmphasized,
		textAlign = TextAlign.Center,
		modifier = Modifier.semantics { heading() }
	)
	Spacer(Modifier.height(8.dp))
	Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
}

@Composable
private fun LoadFailure(viewModel: VaultViewModel) {
	var confirming by remember { mutableStateOf(false) }
	
	Column(horizontalAlignment = Alignment.CenterHorizontally) {
		Placeholder(Icons.Rounded.HeartBroken, stringResource(R.string.load_failed_title), stringResource(R.string.load_failed_text))
		Row(Modifier.navigationBarsPadding()) {
			TextButton({ confirming = true }, ButtonDefaults.shapes()) { Text(stringResource(R.string.text_start_over)) }
			Spacer(Modifier.width(8.dp))
			Button(viewModel::load, ButtonDefaults.shapes()) { Text(stringResource(R.string.text_try_again)) }
		}
	}
	
	if (confirming) ConfirmDialog(
		icon = Icons.Rounded.HeartBroken,
		title = stringResource(R.string.start_over_title),
		text = stringResource(R.string.start_over_text),
		confirmLabel = stringResource(R.string.text_start_over),
		onConfirm = {
			confirming = false
			viewModel.startOver()
		},
		onDismissRequest = { confirming = false }
	)
}
