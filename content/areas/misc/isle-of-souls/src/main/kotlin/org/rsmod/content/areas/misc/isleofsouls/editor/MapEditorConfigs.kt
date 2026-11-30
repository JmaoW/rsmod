package org.rsmod.content.areas.misc.isleofsouls.editor

import org.rsmod.api.type.editors.obj.ObjEditor
import org.rsmod.api.type.refs.obj.ObjReferences

typealias editor_objs = MapEditorObjs

/**
 * The wand is the quest item from What Lies Below (Surok's glowing wand): nothing in the league
 * uses it, and a wand looks the part.
 */
object MapEditorObjs : ObjReferences() {
    val wand = find("surok_glowingwand")
}

/** Names the wand and gives it the editor's options. Needs `packCache` to show in the client. */
internal object MapEditorWandEdits : ObjEditor() {
    init {
        edit(editor_objs.wand) {
            name = "Map editor wand"
            desc = "Use it on a loc to select it. Admins only."
            iop1 = "Rotate"
            iop2 = "Move here"
            iop3 = "Delete"
            iop4 = "Undo"
        }
    }
}
