// Sends a question without loading the page again. Without this file, the chat still works with a reload.

const conversation = document.querySelector('.conversation');
const field = document.getElementById('question');
const problem = document.getElementById('problem');
let waiting = false;

/** Shows the question at once, and "Thinking..." until the answer is here. */
function showWaiting(question) {
    const article = document.createElement('article');
    article.className = 'exchange';
    const asked = document.createElement('p');
    asked.className = 'question';
    asked.textContent = question; // never innerHTML: the text comes from a person
    const thinking = document.createElement('p');
    thinking.className = 'thinking';
    thinking.textContent = 'Thinking...';
    article.append(asked, thinking);
    conversation.append(article);
    article.scrollIntoView();
    return article;
}

/** Sends one of the forms, and puts the answer into the page. */
async function ask(event) {
    event.preventDefault();
    const form = event.target;
    const button = event.submitter;
    const typed = form.classList.contains('typed');
    if (waiting || (typed && !field.value.trim())) {
        return;
    }
    waiting = true;
    problem.hidden = true;
    const data = new FormData(form, button); // with the topic of the button, and the hidden CSRF token
    const article = showWaiting(typed ? field.value.trim() : button.title || button.textContent);
    try {
        const answer = await fetch(form.action,
                { method: 'POST', body: new URLSearchParams(data), headers: { 'X-Requested-With': 'fetch' } });
        if (answer.redirected || answer.status === 403) {
            location.reload(); // the login has ended; the server now shows the login page
            return;
        }
        if (!answer.ok) {
            throw new Error('Status ' + answer.status);
        }
        const html = await answer.text(); // made by our server, which has escaped all texts
        document.getElementById('latest')?.removeAttribute('id');
        article.insertAdjacentHTML('afterend', html);
        if (typed) {
            field.value = '';
        }
    } catch (error) {
        problem.hidden = false; // a typed question stays in the field
    } finally {
        article.remove();
        waiting = false;
    }
    document.getElementById('latest')?.scrollIntoView();
    field.focus({ preventScroll: true });
}

document.querySelectorAll('.ask').forEach(form => form.addEventListener('submit', ask));
document.getElementById('latest')?.scrollIntoView();
