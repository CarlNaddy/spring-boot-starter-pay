// Minimal helper: POST a form as JSON to a pay-auth endpoint, carrying the CSRF
// token from the <meta> tags the templates render.
function submitJson(event, url, redirectTo) {
    event.preventDefault();
    var form = event.target;
    var body = {};
    Array.prototype.forEach.call(form.elements, function (el) {
        if (el.name) {
            body[el.name] = el.value;
        }
    });
    var header = document.querySelector('meta[name="_csrf_header"]').content;
    var token = document.querySelector('meta[name="_csrf"]').content;
    var headers = { 'Content-Type': 'application/json' };
    headers[header] = token;
    fetch(url, { method: 'POST', headers: headers, body: JSON.stringify(body) })
        .then(function (res) {
            var msg = document.getElementById('msg');
            if (res.ok) {
                msg.textContent = 'Success. Check the application log for the email link.';
                if (redirectTo) {
                    window.setTimeout(function () { window.location = redirectTo; }, 1500);
                }
            } else {
                msg.textContent = 'Request failed: ' + res.status;
            }
        });
    return false;
}
