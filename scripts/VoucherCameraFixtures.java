import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
import com.phototags.voucher.VoucherQrDecoder;

class VoucherCameraFixtures {
    public static void main(String[] args) throws Exception {
        String code = "ABCD2345";
        BitMatrix qr = new com.google.zxing.qrcode.QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 116, 116);
        int width = 640, height = 480;
        for (int[] levels : new int[][] {{0,255}, {110,122}, {100,120}, {110,140}}) {
            byte[] frame = new byte[width * height];
            java.util.Arrays.fill(frame, (byte)levels[1]);
            int left = (width - qr.getWidth()) / 2, top = (height - qr.getHeight()) / 2;
            for (int y=0; y<qr.getHeight(); y++) for (int x=0; x<qr.getWidth(); x++)
                frame[(top+y)*width+left+x] = (byte)(qr.get(x,y) ? levels[0] : levels[1]);
            String actual = VoucherQrDecoder.INSTANCE.decode(frame, width, height);
            System.out.printf("Camera fixture black=%d white=%d, QR=116px in 640x480: %s%n", levels[0], levels[1], code.equals(actual) ? "DECODED" : "MISSED");
        }
    }
}
