package com.teamterra.stockbridge.feature.stock.ui

import androidx.core.content.FileProvider

/** Dedicated FileProvider for temporary full-resolution bill photo camera captures (deleted immediately after encoding). */
class BillPhotoFileProvider : FileProvider()
