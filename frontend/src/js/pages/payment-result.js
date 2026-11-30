import { gql } from '../api.js';
import { setFlash } from '../flash.js';

// VNPay (hoặc cổng giả lập) chuyển về đây kèm query string đã ký -> backend xác minh chữ ký & kích hoạt vé
async function verify() {
    const queryString = window.location.search.slice(1);
    try {
        const data = await gql('mutation($q: String!) { vnpayReturn(queryString: $q) { success message paymentRef } }', { q: queryString });
        const result = data.vnpayReturn;
        if (result.success) {
            setFlash('success', result.message);
            window.location.replace('my-tickets.html');
        } else {
            setFlash('danger', result.message);
            window.location.replace(result.paymentRef ? `payment.html?ref=${encodeURIComponent(result.paymentRef)}` : 'index.html');
        }
    } catch (error) {
        if (error.redirecting) return;
        setFlash('danger', error.message);
        window.location.replace('my-tickets.html');
    }
}

verify();
