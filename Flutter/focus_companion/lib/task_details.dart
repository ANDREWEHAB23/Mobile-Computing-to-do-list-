import 'package:flutter/material.dart';

class TaskDetailsScreen extends StatelessWidget {
  final String taskNumber; // First parameter
  final String taskName;   // Second parameter

  const TaskDetailsScreen({
    super.key,
    required this.taskNumber,
    required this.taskName,
  });

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      appBar: AppBar(
        title: const Text(
          'Task Details',
          style: TextStyle(fontWeight: FontWeight.bold),
        ),
        backgroundColor: Colors.purpleAccent,
      ),
      body: Center(
        child: Padding(
          padding: const EdgeInsets.all(16.0),
          child: Column(
            mainAxisAlignment: MainAxisAlignment.center,
            children: [
              Text(
                taskNumber,
                style: const TextStyle(fontSize: 18),
              ),
              const SizedBox(height: 12),
              Text(
                taskName,
                style: const TextStyle(
                  fontSize: 24,
                  fontWeight: FontWeight.bold,
                ),
              ),
              const SizedBox(height: 24),
              ElevatedButton(
                onPressed: () {
                  Navigator.pop(context); // Go back to the first screen
                },
                child: const Text('Go Back to Task List'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
