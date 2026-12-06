package app.callercompass

import android.Manifest
import android.app.Activity
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var phone: EditText
    private lateinit var title: TextView
    private lateinit var details: TextView
    private lateinit var lookup: PhoneLookup

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        phone = findViewById(R.id.phoneNumber)
        title = findViewById(R.id.resultTitle)
        details = findViewById(R.id.resultDetails)
        lookup = PhoneLookup(this)
        findViewById<Button>(R.id.lookupButton).setOnClickListener { showLookup() }
        findViewById<Button>(R.id.requestContactsButton).setOnClickListener {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 7)
        }
        findViewById<Button>(R.id.reportSpamButton).setOnClickListener {
            val number = lookup.normalize(phone.text.toString())
            if (number.length < 10) {
                Toast.makeText(this, "Enter a valid number first", Toast.LENGTH_SHORT).show()
            } else {
                getSharedPreferences("reports", MODE_PRIVATE).edit().putBoolean(number, true).apply()
                showLookup()
            }
        }
    }

    private fun showLookup() {
        val result = lookup.lookup(phone.text.toString())
        title.text = result.title
        details.text = result.details
    }
}
