package com.saadm.zenith.ui.add

import com.saadm.zenith.data.entity.CategoryEntity

/** The category an entry will be saved under: the picked one if it fits the type, else the default. */
fun effectiveCategory(categories: List<CategoryEntity>, pickedId: Long?, defaultId: Long?): CategoryEntity? =
    categories.firstOrNull { it.id == pickedId } ?: categories.firstOrNull { it.id == defaultId }
