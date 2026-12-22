package com.example.data.repository

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.core.formatBrl
import com.example.core.formatDateTime
import com.example.data.model.Order
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.UUID

data class PairedPrinter(
    val name: String,
    val address: String
)

class ThermalPrinterManager(private val context: Context) {

    private val sppUuid: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

    private fun getBluetoothAdapter(): BluetoothAdapter? {
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter
    }

    @SuppressLint("MissingPermission")
    fun listPairedPrinters(): Result<List<PairedPrinter>> {
        return try {
            val adapter = getBluetoothAdapter()
                ?: return Result.failure(IllegalStateException("Bluetooth não disponível neste dispositivo."))
            if (!adapter.isEnabled) {
                return Result.failure(IllegalStateException("Ative o Bluetooth para listar impressoras pareadas."))
            }
            val bonded: Set<BluetoothDevice> = adapter.bondedDevices.orEmpty()
            val printers = bonded.map {
                PairedPrinter(
                    name = it.name?.takeIf { n -> n.isNotBlank() } ?: "Impressora Bluetooth",
                    address = it.address
                )
            }
            Result.success(printers)
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Permissão de Bluetooth necessária para vincular impressora."))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatReceiptText(storeName: String, order: Order, widthMm: Int): String {
        val cols = if (widthMm <= 58) 32 else 42
        val divider = "-".repeat(cols)
        val eqDivider = "=".repeat(cols)
        return buildString {
            appendLine(eqDivider)
            appendLine(storeName.uppercase().take(cols))
            appendLine("COMANDA ${order.orderNumber}  [${order.channelEnum.label.uppercase()}]")
            appendLine("DATA: ${formatDateTime(order.createdAt)}")
            appendLine(divider)
            appendLine("CLIENTE: ${order.customerName}")
            if (order.customerPhone.isNotBlank()) {
                appendLine("TEL: ${order.customerPhone}")
            }
            appendLine("ENDERECO: ${order.deliveryAddress}")
            if (order.neighborhood.isNotBlank()) {
                appendLine("BAIRRO: ${order.neighborhood}")
            }
            appendLine(divider)
            appendLine("ITENS:")
            order.itemsSummary.split(",", "\n").map { it.trim() }.filter { it.isNotBlank() }.forEach {
                appendLine(" * $it")
            }
            if (order.notes.isNotBlank()) {
                appendLine(divider)
                appendLine("OBS: ${order.notes}")
            }
            if (order.aiNote.isNotBlank()) {
                appendLine(divider)
                appendLine("[IA]: ${order.aiNote}")
            }
            appendLine(divider)
            appendLine("TAXA ENTREGA: ${formatBrl(order.deliveryFeeCents)}")
            appendLine("TOTAL: ${formatBrl(order.totalCents)}")
            appendLine("PAGAMENTO: ${order.paymentMethodEnum.label.uppercase()}")
            if (order.assignedCourierName.isNotBlank()) {
                appendLine("MOTOBOY: ${order.assignedCourierName}")
            }
            appendLine(eqDivider)
            appendLine("RotaIA - Impressao Automatica")
            appendLine()
            appendLine()
        }
    }

    private fun buildEscPosBytes(receiptText: String): ByteArray {
        val out = ByteArrayOutputStream()
        // ESC @ - Initialize printer
        out.write(byteArrayOf(0x1B, 0x40))
        // Left align
        out.write(byteArrayOf(0x1B, 0x61, 0x00))
        // Receipt body (ISO-8859-1 handles Portuguese characters on most thermal printers)
        out.write(receiptText.toByteArray(Charset.forName("ISO-8859-1")))
        // Feed 4 lines & partial cut (GS V 66 0)
        out.write(byteArrayOf(0x0A, 0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00))
        return out.toByteArray()
    }

    @SuppressLint("MissingPermission")
    suspend fun printViaBluetooth(
        printerAddress: String,
        storeName: String,
        order: Order,
        paperWidthMm: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val adapter = getBluetoothAdapter()
                ?: return@withContext Result.failure(IllegalStateException("Bluetooth não disponível."))
            if (printerAddress.isBlank()) {
                return@withContext Result.failure(IllegalStateException("Nenhuma impressora Bluetooth vinculada."))
            }
            val device = adapter.getRemoteDevice(printerAddress)
            adapter.cancelDiscovery()
            val socket = device.createRfcommSocketToServiceRecord(sppUuid)
            socket.use { s ->
                s.connect()
                val text = formatReceiptText(storeName, order, paperWidthMm)
                val bytes = buildEscPosBytes(text)
                s.outputStream.write(bytes)
                s.outputStream.flush()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            Result.failure(IllegalStateException("Permissão de Bluetooth negada."))
        } catch (e: Exception) {
            Result.failure(Exception("Não foi possível conectar à impressora (${e.localizedMessage ?: "verifique se está ligada"})."))
        }
    }

    fun printViaSystemSpooler(storeName: String, order: Order, paperWidthMm: Int) {
        val text = formatReceiptText(storeName, order, paperWidthMm)
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
        val html = """
            <html>
              <head>
                <style>
                  body { font-family: monospace; font-size: 11px; margin: 8px; white-space: pre-wrap; color: #111; }
                </style>
              </head>
              <body>$text</body>
            </html>
        """.trimIndent()
        val webView = WebView(context)
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter: PrintDocumentAdapter = view.createPrintDocumentAdapter("Comanda_${order.orderNumber}")
                val jobName = "RotaIA Comanda ${order.orderNumber}"
                printManager.print(jobName, adapter, PrintAttributes.Builder().build())
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    fun supportsRuntimeBluetoothConnect(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
}
