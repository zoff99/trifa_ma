/*
 * VFS browser (encrypted storage browser).
 * SPDX-License-Identifier: GPL-2.0-or-later
 *
 * This program is free software; you may redistribute and/or modify it under
 * the GNU General Public License, version 2 or (at your option) any later version.
 * Distributed without ANY WARRANTY; see LICENSE-zzGPLv2 and LICENSE-GPLv3.
 */
package com.zoffcc.applications.trifa;

/**
 * One row of the VFS browser: a folder or a file of the encrypted storage.
 * Plain data holder, filled by VfsDirLoader and VfsScanner.
 */
final class VfsEntry
{
    // what kind of entry this is (decides icon and color)
    static final int KIND_FOLDER = 0;
    static final int KIND_VIDEO = 1;
    static final int KIND_IMAGE = 2;
    static final int KIND_AUDIO = 3;
    static final int KIND_DOC = 4;
    static final int KIND_OTHER = 5;
    static final int KIND_COUNT = 6;

    // full path inside the VFS, e.g. "/datadir/files/<pubkey>/photo.jpg"
    String path = "";
    // file name only
    String name = "";
    // name to show: folders named like a friend pubkey show the friend name
    String display_name = "";
    boolean is_dir = false;
    // size in bytes, always 0 for folders
    long size = 0L;
    // last modified time in ms since 1970, 0 if unknown
    long mtime = 0L;
    int kind = KIND_OTHER;
    // name of the folder the file lives in, only used in the flat lists
    // (largest files, search everywhere)
    String parent_label = "";
}
