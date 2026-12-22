package app.playerm.ui

import java.awt.Component
import java.awt.Container
import java.awt.datatransfer.DataFlavor
import java.awt.dnd.DnDConstants
import java.awt.dnd.DropTarget
import java.awt.dnd.DropTargetAdapter
import java.awt.dnd.DropTargetDragEvent
import java.awt.dnd.DropTargetDropEvent
import java.io.File
import javax.swing.JFrame

/**
 * Kéo thả file vào cửa sổ (HANDOFF mục 31, 32). Khung bên trong của Compose (ComposeWindowPanel, con của contentPane)
 * có DropTarget riêng và từ chối mọi thứ, nên phải thay đúng DropTarget đó; đặt ở contentPane thì không bao giờ nhận.
 *
 * Chỉ nhận kiểu CHÉP (ACTION_COPY). Không dùng Modifier.dragAndDropTarget: Compose nhận theo kiểu người kéo chọn, kéo từ
 * Explorer thường là CHUYỂN, và Explorer có thể xoá file gốc khi chương trình nhận báo "đã chuyển".
 */
object FileDrop {
    fun install(window: JFrame, onFiles: (List<File>) -> Unit) {
        val targets = ArrayList<Component>()
        fun walk(c: Component) {
            if (c.dropTarget != null) targets += c
            if (c is Container) c.components.forEach { walk(it) }
        }
        walk(window.contentPane)
        if (targets.isEmpty()) targets += window.contentPane
        for (c in targets) {
            c.dropTarget = DropTarget(c, DnDConstants.ACTION_COPY, Listener(onFiles), true)
        }
    }

    private class Listener(private val onFiles: (List<File>) -> Unit) : DropTargetAdapter() {
        private fun check(e: DropTargetDragEvent) {
            if (e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) e.acceptDrag(DnDConstants.ACTION_COPY) else e.rejectDrag()
        }

        override fun dragEnter(e: DropTargetDragEvent) = check(e)
        override fun dragOver(e: DropTargetDragEvent) = check(e)
        override fun dropActionChanged(e: DropTargetDragEvent) = check(e)

        override fun drop(e: DropTargetDropEvent) {
            if (!e.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) {
                e.rejectDrop()
                return
            }
            val files = try {
                e.acceptDrop(DnDConstants.ACTION_COPY)
                (e.transferable.getTransferData(DataFlavor.javaFileListFlavor) as? List<*>).orEmpty().filterIsInstance<File>()
            } catch (_: Exception) {
                e.dropComplete(false)
                return
            }
            e.dropComplete(true)
            onFiles(files)
        }
    }
}
